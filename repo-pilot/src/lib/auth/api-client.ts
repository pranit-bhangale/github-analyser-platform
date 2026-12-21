import type { AuthActivityEntry } from '@/lib/auth/types'

export const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/+$/, '')

const REFRESH_ENDPOINT = '/api/v1/auth/refresh'
const LOGOUT_ENDPOINT = '/api/v1/auth/logout'

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly path: string
  readonly timestamp?: string

  constructor(status: number, message: string, path: string, code = 'API_ERROR', timestamp?: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.path = path
    this.timestamp = timestamp
  }
}

type ActivityListener = (entry: AuthActivityEntry) => void
type SessionExpiredListener = (reason: string) => void

let activityListener: ActivityListener | null = null
let sessionExpiredListener: SessionExpiredListener | null = null

/**
 * Single-flight refresh mutex: prevents parallel 401 responses from triggering
 * concurrent refresh rotations (which would trip backend reuse detection).
 */
let refreshInFlight: Promise<boolean> | null = null

export function setActivityListener(listener: ActivityListener | null) {
  activityListener = listener
}

export function setSessionExpiredListener(listener: SessionExpiredListener | null) {
  sessionExpiredListener = listener
}

function recordActivity(entry: Omit<AuthActivityEntry, 'id' | 'timestamp'>) {
  if (!activityListener) return
  activityListener({
    ...entry,
    id: crypto.randomUUID(),
    timestamp: new Date().toISOString(),
  })
}

export function buildApiUrl(path: string): string {
  return `${API_BASE_URL}${path.startsWith('/') ? path : `/${path}`}`
}

export function getGitHubLoginUrl(): string {
  return buildApiUrl('/api/v1/auth/login')
}

interface BackendApiErrorPayload {
  timestamp?: string
  status?: number
  error?: string
  code?: string
  message?: string
  path?: string
}

async function parseErrorPayload(response: Response): Promise<{
  code: string
  message: string
  timestamp?: string
}> {
  try {
    const data = (await response.json()) as BackendApiErrorPayload
    return {
      code: data.code || 'API_ERROR',
      message: data.message || data.error || `Request failed with status ${response.status}`,
      timestamp: data.timestamp,
    }
  } catch {
    return {
      code: 'API_ERROR',
      message: `Request failed with status ${response.status}`,
    }
  }
}

async function parseErrorMessage(response: Response): Promise<string> {
  return (await parseErrorPayload(response)).message
}

/**
 * Issues a single POST /api/v1/auth/refresh request using HttpOnly cookies.
 * Concurrent callers await the same in-flight promise.
 */
export async function performTokenRefresh(options?: { emitOnFailure?: boolean }): Promise<boolean> {
  if (refreshInFlight) {
    return refreshInFlight
  }

  refreshInFlight = (async () => {
    const started = performance.now()
    try {
      const response = await fetch(buildApiUrl(REFRESH_ENDPOINT), {
        method: 'POST',
        credentials: 'include',
        headers: {
          Accept: 'application/json',
        },
      })
      const durationMs = Math.round(performance.now() - started)

      if (response.ok) {
        recordActivity({
          method: 'POST',
          endpoint: REFRESH_ENDPOINT,
          status: response.status,
          outcome: 'refreshed',
          detail: 'Rotated HttpOnly access & refresh cookies',
          durationMs,
        })
        return true
      }

      const detail = await parseErrorMessage(response)
      recordActivity({
        method: 'POST',
        endpoint: REFRESH_ENDPOINT,
        status: response.status,
        outcome: response.status === 401 ? 'unauthorized' : 'error',
        detail,
        durationMs,
      })

      if (options?.emitOnFailure) {
        sessionExpiredListener?.('session_expired')
      }
      return false
    } catch {
      const durationMs = Math.round(performance.now() - started)
      recordActivity({
        method: 'POST',
        endpoint: REFRESH_ENDPOINT,
        status: null,
        outcome: 'error',
        detail: 'Network error while rotating refresh token',
        durationMs,
      })
      return false
    } finally {
      refreshInFlight = null
    }
  })()

  return refreshInFlight
}

export interface ApiFetchOptions extends RequestInit {
  /** Skip automatic 401 -> refresh -> replay behavior for this call. */
  skipAuthRefresh?: boolean
  /** Suppress emitting the global session-expired event when refresh fails. */
  suppressSessionExpiredEvent?: boolean
  /** Record this call in the auth activity feed. */
  trackActivity?: boolean
  /** Human-readable label for the activity feed. */
  activityDetail?: string
}

/**
 * Credentialed fetch wrapper for all HttpOnly cookie-authenticated backend endpoints.
 * Automatically performs single-flight refresh rotation and replays once on HTTP 401.
 */
export async function apiFetch(path: string, init: ApiFetchOptions = {}): Promise<Response> {
  const {
    skipAuthRefresh = false,
    suppressSessionExpiredEvent = false,
    trackActivity = false,
    activityDetail,
    headers,
    ...rest
  } = init

  const method = (rest.method ?? 'GET').toUpperCase() as 'GET' | 'POST'
  const isAuthBypassPath = path === REFRESH_ENDPOINT || path === LOGOUT_ENDPOINT
  const started = performance.now()

  const execute = () =>
    fetch(buildApiUrl(path), {
      ...rest,
      credentials: 'include',
      headers: {
        Accept: 'application/json',
        ...headers,
      },
    })

  let response: Response
  try {
    response = await execute()
  } catch (err) {
    if (trackActivity) {
      recordActivity({
        method,
        endpoint: path,
        status: null,
        outcome: 'error',
        detail: 'Network error reaching backend',
        durationMs: Math.round(performance.now() - started),
      })
    }
    throw err
  }

  if (response.status === 401 && !skipAuthRefresh && !isAuthBypassPath) {
    if (trackActivity) {
      recordActivity({
        method,
        endpoint: path,
        status: 401,
        outcome: 'unauthorized',
        detail: 'Access cookie missing or expired — attempting silent refresh',
        durationMs: Math.round(performance.now() - started),
      })
    }

    const refreshed = await performTokenRefresh({
      emitOnFailure: !suppressSessionExpiredEvent,
    })

    if (refreshed) {
      const retryStarted = performance.now()
      response = await execute()
      if (trackActivity) {
        recordActivity({
          method,
          endpoint: path,
          status: response.status,
          outcome: response.ok ? 'success' : response.status === 401 ? 'unauthorized' : 'error',
          detail: response.ok
            ? `${activityDetail ?? 'Request succeeded'} (after refresh)`
            : await parseErrorMessage(response.clone()),
          durationMs: Math.round(performance.now() - retryStarted),
        })
      }
      return response
    }

    return response
  }

  if (trackActivity) {
    recordActivity({
      method,
      endpoint: path,
      status: response.status,
      outcome: response.ok ? 'success' : response.status === 401 ? 'unauthorized' : 'error',
      detail: response.ok
        ? (activityDetail ?? 'Request succeeded')
        : await parseErrorMessage(response.clone()),
      durationMs: Math.round(performance.now() - started),
    })
  }

  return response
}

export async function apiJson<T>(path: string, init: ApiFetchOptions = {}): Promise<T> {
  const response = await apiFetch(path, init)
  if (!response.ok) {
    const payload = await parseErrorPayload(response)
    throw new ApiError(response.status, payload.message, path, payload.code, payload.timestamp)
  }
  return (await response.json()) as T
}
