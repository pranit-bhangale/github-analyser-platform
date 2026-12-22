import { apiJson, buildApiUrl, performTokenRefresh } from '@/lib/auth/api-client'
import type { RepoSummary, RepoSyncStatus } from '@/lib/repos/types'

export interface RepoStreamHandlers {
  onRepo: (repo: RepoSummary) => void
  onStatus: (status: RepoSyncStatus) => void
  onSummary: (status: RepoSyncStatus) => void
  onDone: () => void
  onError: (message: string) => void
}

export function fetchRepos(): Promise<RepoSummary[]> {
  return apiJson<RepoSummary[]>('/api/v1/repos')
}

export function fetchRepoSyncStatus(): Promise<RepoSyncStatus> {
  return apiJson<RepoSyncStatus>('/api/v1/repos/sync/status')
}

export function triggerRepoSync(): Promise<RepoSyncStatus> {
  return apiJson<RepoSyncStatus>('/api/v1/repos/sync', { method: 'POST' })
}

/**
 * Connects to the backend SSE endpoint (`/api/v1/repos/stream`) with HttpOnly cookies.
 * Returns a cleanup function that closes the underlying {@link EventSource}.
 */
export function openRepoStream(
  options: { refresh?: boolean },
  handlers: RepoStreamHandlers,
): () => void {
  let closed = false
  let retriedAfterRefresh = false
  let completed = false
  let source: EventSource | null = null

  const url = buildApiUrl(`/api/v1/repos/stream?refresh=${options.refresh ? 'true' : 'false'}`)

  const parseJson = <T>(raw: string): T | null => {
    try {
      return JSON.parse(raw) as T
    } catch {
      return null
    }
  }

  const connect = () => {
    if (closed) return
    source = new EventSource(url, { withCredentials: true })

    source.addEventListener('repo', (event) => {
      const repo = parseJson<RepoSummary>((event as MessageEvent<string>).data)
      if (repo) handlers.onRepo(repo)
    })

    source.addEventListener('sync-status', (event) => {
      const status = parseJson<RepoSyncStatus>((event as MessageEvent<string>).data)
      if (status) handlers.onStatus(status)
    })

    source.addEventListener('sync-summary', (event) => {
      const summary = parseJson<RepoSyncStatus>((event as MessageEvent<string>).data)
      if (summary) handlers.onSummary(summary)
    })

    source.addEventListener('done', () => {
      completed = true
      source?.close()
      source = null
      handlers.onDone()
    })

    source.addEventListener('stream-error', () => {
      completed = true
      source?.close()
      source = null
      handlers.onError('Repository stream encountered an error.')
    })

    source.onerror = () => {
      if (closed || completed) return
      source?.close()
      source = null

      if (!retriedAfterRefresh) {
        retriedAfterRefresh = true
        void performTokenRefresh({ emitOnFailure: false }).then((refreshed) => {
          if (closed || completed) return
          if (refreshed) {
            connect()
          } else {
            handlers.onError('Unable to maintain live repository stream. Click Sync to retry.')
          }
        })
        return
      }
      handlers.onError('Live repository stream disconnected. Click Sync to retry.')
    }
  }

  connect()

  return () => {
    closed = true
    source?.close()
    source = null
  }
}
