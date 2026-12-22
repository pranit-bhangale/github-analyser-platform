import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  Archive,
  Check,
  CheckCircle2,
  Copy,
  ExternalLink,
  GitBranch,
  GitFork,
  Globe,
  Lock,
  RefreshCw,
  Search,
  ShieldCheck,
  Star,
  UserCheck,
} from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { useAuth } from '@/contexts/AuthContext'
import { openRepoStream } from '@/lib/repos/repos-api'
import type { RepoSummary, RepoSyncStatus } from '@/lib/repos/types'
import { cn } from '@/lib/utils'

const LANGUAGE_COLORS: Record<string, string> = {
  Java: 'bg-orange-500',
  TypeScript: 'bg-blue-500',
  JavaScript: 'bg-yellow-400',
  Python: 'bg-sky-500',
  Go: 'bg-cyan-500',
  Rust: 'bg-amber-700',
  Kotlin: 'bg-violet-500',
  HTML: 'bg-rose-500',
  CSS: 'bg-indigo-500',
  Shell: 'bg-emerald-500',
  SQL: 'bg-teal-500',
}

function formatTime(date: Date | null): string {
  if (!date) return '—'
  return date.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })
}

function formatRelative(iso: string | null): string {
  if (!iso) return '—'
  const date = new Date(iso)
  const diffSec = Math.max(0, Math.floor((Date.now() - date.getTime()) / 1000))
  if (diffSec < 60) return 'just now'
  const diffMin = Math.floor(diffSec / 60)
  if (diffMin < 60) return `${diffMin}m ago`
  const diffHr = Math.floor(diffMin / 60)
  if (diffHr < 24) return `${diffHr}h ago`
  const diffDays = Math.floor(diffHr / 24)
  if (diffDays < 30) return `${diffDays}d ago`
  return date.toLocaleDateString()
}

function compareRepos(a: RepoSummary, b: RepoSummary): number {
  const aTime = a.pushedAt ? new Date(a.pushedAt).getTime() : 0
  const bTime = b.pushedAt ? new Date(b.pushedAt).getTime() : 0
  if (bTime !== aTime) return bTime - aTime
  return a.fullName.localeCompare(b.fullName)
}

export function DashboardPage() {
  const navigate = useNavigate()
  const { user, lastVerifiedAt, isRefreshing, checkSession, manualRefresh } = useAuth()
  const [banner, setBanner] = useState<{ kind: 'success' | 'error'; text: string } | null>(null)
  const [isVerifying, setIsVerifying] = useState(false)

  const [reposById, setReposById] = useState<Map<number, RepoSummary>>(() => new Map())
  const [recentRepoIds, setRecentRepoIds] = useState<Set<number>>(() => new Set())
  const [syncStatus, setSyncStatus] = useState<RepoSyncStatus | null>(null)
  const [isStreaming, setIsStreaming] = useState(false)
  const [streamError, setStreamError] = useState<string | null>(null)
  const [searchQuery, setSearchQuery] = useState('')
  const [visibilityFilter, setVisibilityFilter] = useState<'all' | 'public' | 'private'>('all')
  const [copiedSha, setCopiedSha] = useState<string | null>(null)
  const closeStreamRef = useRef<(() => void) | null>(null)

  useEffect(() => {
    if (!banner) return
    const timer = window.setTimeout(() => setBanner(null), 2500)
    return () => window.clearTimeout(timer)
  }, [banner])

  const markRecent = useCallback((githubRepoId: number) => {
    setRecentRepoIds((prev) => {
      const next = new Set(prev)
      next.add(githubRepoId)
      return next
    })
    window.setTimeout(() => {
      setRecentRepoIds((prev) => {
        if (!prev.has(githubRepoId)) return prev
        const next = new Set(prev)
        next.delete(githubRepoId)
        return next
      })
    }, 2000)
  }, [])

  const startStream = useCallback(
    (refresh: boolean) => {
      closeStreamRef.current?.()
      setStreamError(null)
      setIsStreaming(true)

      closeStreamRef.current = openRepoStream(
        { refresh },
        {
          onRepo: (repo) => {
            setReposById((prev) => {
              const next = new Map(prev)
              next.set(repo.githubRepoId, repo)
              return next
            })
            if (repo.changed) {
              markRecent(repo.githubRepoId)
            }
          },
          onStatus: (status) => {
            setSyncStatus(status)
          },
          onSummary: (summary) => {
            setSyncStatus(summary)
            if (summary.state === 'FAILED' && summary.errorMessage) {
              setStreamError(summary.errorMessage)
            }
          },
          onDone: () => {
            setIsStreaming(false)
            closeStreamRef.current = null
          },
          onError: (message) => {
            setIsStreaming(false)
            setStreamError(message)
            closeStreamRef.current = null
          },
        },
      )
    },
    [markRecent],
  )

  useEffect(() => {
    startStream(false)
    return () => {
      closeStreamRef.current?.()
      closeStreamRef.current = null
    }
  }, [startStream])

  const repos = useMemo(() => {
    const query = searchQuery.trim().toLowerCase()
    return Array.from(reposById.values())
      .filter((repo) => {
        if (visibilityFilter === 'public' && repo.isPrivate) return false
        if (visibilityFilter === 'private' && !repo.isPrivate) return false
        if (!query) return true
        return (
          repo.fullName.toLowerCase().includes(query) ||
          (repo.description ?? '').toLowerCase().includes(query) ||
          (repo.primaryLanguage ?? '').toLowerCase().includes(query) ||
          (repo.defaultBranch ?? '').toLowerCase().includes(query) ||
          (repo.headCommitSha ?? '').toLowerCase().includes(query)
        )
      })
      .sort(compareRepos)
  }, [reposById, searchQuery, visibilityFilter])

  const handleCopySha = async (sha: string) => {
    try {
      await navigator.clipboard.writeText(sha)
      setCopiedSha(sha)
      window.setTimeout(() => setCopiedSha((prev) => (prev === sha ? null : prev)), 1500)
    } catch {
      // Clipboard API may be unavailable in insecure contexts.
    }
  }

  const handleRotate = async () => {
    setBanner(null)
    const ok = await manualRefresh()
    if (ok) {
      setBanner({
        kind: 'success',
        text: 'Refresh token rotated and new HttpOnly cookie pair verified.',
      })
    } else {
      navigate('/login?error=session_expired', { replace: true })
    }
  }

  const handleVerifyMe = async () => {
    setBanner(null)
    setIsVerifying(true)
    try {
      const result = await checkSession({ silent: true })
      if (result.ok) {
        setBanner({ kind: 'success', text: 'Verified active session.' })
      } else {
        setBanner({ kind: 'error', text: 'Session verification failed. Please sign in again.' })
      }
    } finally {
      setIsVerifying(false)
    }
  }

  const totalRepos = reposById.size
  const privateCount = useMemo(
    () => Array.from(reposById.values()).filter((r) => r.isPrivate).length,
    [reposById],
  )
  const syncInFlight = isStreaming || syncStatus?.state === 'RUNNING'
  const syncBadgeVariant =
    syncStatus?.state === 'FAILED' ? 'destructive' : syncInFlight ? 'info' : 'success'
  const syncLabel =
    syncStatus?.state === 'FAILED'
      ? 'Sync Failed'
      : syncInFlight
        ? syncStatus && syncStatus.totalExpected > 0
          ? `Streaming ${syncStatus.processed}/${syncStatus.totalExpected}`
          : 'Streaming…'
        : 'Synced'
  const progressPct =
    syncStatus && syncStatus.totalExpected > 0
      ? Math.min(100, Math.round((syncStatus.processed / syncStatus.totalExpected) * 100))
      : 0

  return (
    <div className="space-y-6">
      {/* Page Header */}
      <div className="flex flex-col justify-between gap-4 border-b border-border pb-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-foreground">Overview</h1>
          <p className="mt-0.5 text-xs text-muted-foreground">
            Authenticated GitHub OAuth2 session and live repository card stream.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Button
            variant="outline"
            size="sm"
            onClick={() => void handleVerifyMe()}
            disabled={isVerifying}
          >
            <CheckCircle2 className={cn('size-3.5', isVerifying && 'animate-spin')} />
            <span>Verify /me</span>
          </Button>
          <Button
            variant="outline"
            size="sm"
            onClick={() => startStream(true)}
            disabled={syncInFlight}
          >
            <RefreshCw className={cn('size-3.5', syncInFlight && 'animate-spin')} />
            <span>Sync Repos</span>
          </Button>
          <Button
            variant="default"
            size="sm"
            onClick={() => void handleRotate()}
            disabled={isRefreshing}
          >
            <RefreshCw className={cn('size-3.5', isRefreshing && 'animate-spin')} />
            <span>Rotate Token</span>
          </Button>
        </div>
      </div>

      {banner && (
        <div
          className={cn(
            'rounded-lg border p-3 text-xs font-medium',
            banner.kind === 'success'
              ? 'border-emerald-500/20 bg-emerald-500/10 text-emerald-600 dark:text-emerald-400'
              : 'border-red-500/20 bg-red-500/10 text-red-600 dark:text-red-400',
          )}
        >
          {banner.text}
        </div>
      )}

      {/* KPI Row */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <Card className="p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-muted-foreground">Session Status</span>
            <div className="flex size-8 items-center justify-center rounded-lg bg-emerald-500/10 text-emerald-600 dark:text-emerald-400">
              <UserCheck className="size-4" />
            </div>
          </div>
          <div className="mt-3 flex items-center gap-2">
            <span className="text-2xl font-bold text-foreground">Active</span>
            <Badge variant="success" className="px-1.5 py-0 text-[9px]">
              Live
            </Badge>
          </div>
          <p className="mt-1 text-[11px] text-muted-foreground">
            Verified at {formatTime(lastVerifiedAt)}
          </p>
        </Card>

        <Card className="p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-muted-foreground">Role Authority</span>
            <div className="flex size-8 items-center justify-center rounded-lg bg-blue-500/10 text-blue-600 dark:text-blue-400">
              <ShieldCheck className="size-4" />
            </div>
          </div>
          <div className="mt-3 flex items-center gap-2">
            <span className="text-2xl font-bold text-foreground">{user?.role ?? 'USER'}</span>
            <Badge variant="info" className="px-1.5 py-0 text-[9px]">
              Default
            </Badge>
          </div>
        </Card>

        <Card className="p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-medium text-muted-foreground">Repositories</span>
            <div className="flex size-8 items-center justify-center rounded-lg bg-primary/10 text-primary">
              <GitBranch className="size-4" />
            </div>
          </div>
          <div className="mt-3 flex items-center gap-2">
            <span className="text-2xl font-bold text-foreground">{totalRepos}</span>
            <Badge variant={syncBadgeVariant} className="px-1.5 py-0 text-[9px]">
              {syncInFlight && <span className="size-1.5 animate-pulse rounded-full bg-current" />}
              {syncLabel}
            </Badge>
          </div>
          <p className="mt-1 text-[11px] text-muted-foreground">
            {totalRepos - privateCount} public · {privateCount} private
            {syncStatus?.durationMs != null ? ` · ${(syncStatus.durationMs / 1000).toFixed(1)}s` : ''}
          </p>
        </Card>
      </div>

      {/* Live Repository Cards Header */}
      <div className="space-y-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <h2 className="text-sm font-semibold text-foreground">Repositories</h2>
              <Badge variant={syncBadgeVariant} className="px-1.5 py-0 text-[10px]">
                {syncInFlight && (
                  <span className="size-1.5 animate-pulse rounded-full bg-current" />
                )}
                {syncLabel}
              </Badge>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <div className="relative w-full sm:w-64">
              <Search className="pointer-events-none absolute top-1/2 left-2.5 size-3.5 -translate-y-1/2 text-muted-foreground" />
              <Input
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                placeholder="Filter repo, branch, SHA…"
                className="h-8 pl-8 text-xs"
              />
            </div>
            <div className="inline-flex rounded-md border border-border bg-muted/40 p-0.5 text-[11px]">
              {(['all', 'public', 'private'] as const).map((option) => (
                <button
                  key={option}
                  type="button"
                  onClick={() => setVisibilityFilter(option)}
                  className={cn(
                    'rounded px-2.5 py-1 font-medium capitalize transition-colors',
                    visibilityFilter === option
                      ? 'bg-background text-foreground shadow-xs'
                      : 'text-muted-foreground hover:text-foreground',
                  )}
                >
                  {option}
                </button>
              ))}
            </div>
          </div>
        </div>

        {/* Live Progress Bar */}
        {syncInFlight && (
          <Card className="p-3.5">
            <div className="flex items-center justify-between text-[11px]">
              <span className="font-medium text-foreground">
                Live GitHub stream in progress…
              </span>
              <span className="font-mono text-muted-foreground">
                {syncStatus?.processed ?? 0}
                {syncStatus?.totalExpected ? ` / ${syncStatus.totalExpected}` : ''} repos
                {syncStatus
                  ? ` · +${syncStatus.created} new · ${syncStatus.updated} updated · ${syncStatus.unchanged} unchanged`
                  : ''}
              </span>
            </div>
            <div className="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-muted">
              <div
                className="h-full rounded-full bg-primary transition-all duration-500"
                style={{ width: `${syncStatus?.totalExpected ? progressPct : 18}%` }}
              />
            </div>
          </Card>
        )}

        {streamError && (
          <div className="rounded-lg border border-red-500/20 bg-red-500/10 px-4 py-2.5 text-xs text-red-600 dark:text-red-400">
            {streamError}
          </div>
        )}

        {/* Responsive Card Grid */}
        <div className="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
          {repos.map((repo) => {
            const isRecent = recentRepoIds.has(repo.githubRepoId)
            const langColor =
              (repo.primaryLanguage && LANGUAGE_COLORS[repo.primaryLanguage]) || 'bg-muted-foreground/60'

            return (
              <Card
                key={repo.githubRepoId}
                className={cn(
                  'group flex flex-col justify-between gap-4 p-4 transition-all duration-300 hover:border-primary/40 hover:shadow-md animate-in fade-in slide-in-from-bottom-2',
                  isRecent && 'border-primary/50 ring-1 ring-primary/25',
                )}
              >
                <div className="space-y-2.5">
                  {/* Card Top Row */}
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <a
                        href={repo.htmlUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="inline-flex max-w-full items-center gap-1.5 text-sm font-semibold text-foreground transition-colors group-hover:text-primary"
                      >
                        <span className="truncate">{repo.name}</span>
                        <ExternalLink className="size-3 shrink-0 opacity-40 transition-opacity group-hover:opacity-100" />
                      </a>
                      <p className="truncate font-mono text-[10px] text-muted-foreground">
                        {repo.owner}
                      </p>
                    </div>

                    <div className="flex shrink-0 items-center gap-1">
                      {isRecent && (
                        <Badge variant="info" className="px-1.5 py-0 text-[9px]">
                          Live
                        </Badge>
                      )}
                      <Badge
                        variant={repo.isPrivate ? 'outline' : 'secondary'}
                        className="px-1.5 py-0 text-[9px]"
                      >
                        {repo.isPrivate ? <Lock className="size-2.5" /> : <Globe className="size-2.5" />}
                        {repo.isPrivate ? 'Private' : 'Public'}
                      </Badge>
                    </div>
                  </div>

                  {/* Description */}
                  <p className="line-clamp-2 min-h-8 text-xs text-muted-foreground">
                    {repo.description ?? 'No description provided.'}
                  </p>

                  {/* Branch & Commit SHA Row */}
                  <div className="flex flex-wrap items-center gap-2 pt-0.5">
                    {repo.defaultBranch ? (
                      <Badge variant="secondary" className="font-mono text-[10px]">
                        <GitBranch className="size-3" />
                        {repo.defaultBranch}
                      </Badge>
                    ) : (
                      <Badge variant="outline" className="text-[10px] text-muted-foreground">
                        empty repo
                      </Badge>
                    )}

                    {repo.headCommitSha && (
                      <button
                        type="button"
                        onClick={() => void handleCopySha(repo.headCommitSha!)}
                        title={`Copy commit SHA: ${repo.headCommitSha}`}
                        className="inline-flex items-center gap-1.5 rounded-md border border-border bg-muted/40 px-2 py-0.5 font-mono text-[10px] text-foreground transition-colors hover:bg-accent"
                      >
                        <span>{repo.shortCommitSha ?? repo.headCommitSha.slice(0, 7)}</span>
                        {copiedSha === repo.headCommitSha ? (
                          <Check className="size-3 text-emerald-500" />
                        ) : (
                          <Copy className="size-3 opacity-60" />
                        )}
                      </button>
                    )}

                    {repo.isArchived && (
                      <Badge variant="warning" className="px-1.5 py-0 text-[9px]">
                        <Archive className="size-2.5" />
                        Archived
                      </Badge>
                    )}
                    {repo.isFork && (
                      <Badge variant="outline" className="px-1.5 py-0 text-[9px]">
                        <GitFork className="size-2.5" />
                        Fork
                      </Badge>
                    )}
                  </div>
                </div>

                {/* Card Footer */}
                <div className="flex items-center justify-between border-t border-border/60 pt-3 text-[11px] text-muted-foreground">
                  <div className="flex items-center gap-3">
                    {repo.primaryLanguage ? (
                      <span className="inline-flex items-center gap-1.5">
                        <span className={cn('size-2 rounded-full', langColor)} />
                        <span>{repo.primaryLanguage}</span>
                      </span>
                    ) : (
                      <span>—</span>
                    )}
                    <span className="inline-flex items-center gap-1">
                      <Star className="size-3" />
                      {repo.stargazersCount}
                    </span>
                    <span className="inline-flex items-center gap-1">
                      <GitFork className="size-3" />
                      {repo.forksCount}
                    </span>
                  </div>
                  <span>{formatRelative(repo.pushedAt)}</span>
                </div>
              </Card>
            )
          })}

          {/* Streaming Placeholder Card */}
          {syncInFlight && (
            <Card className="flex flex-col justify-between gap-4 border-dashed border-primary/30 bg-muted/20 p-4">
              <div className="space-y-3">
                <div className="flex items-center justify-between">
                  <div className="h-4 w-36 animate-pulse rounded bg-muted" />
                  <div className="h-4 w-12 animate-pulse rounded-full bg-muted" />
                </div>
                <div className="space-y-1.5">
                  <div className="h-3 w-full animate-pulse rounded bg-muted" />
                  <div className="h-3 w-2/3 animate-pulse rounded bg-muted" />
                </div>
                <div className="flex gap-2">
                  <div className="h-5 w-16 animate-pulse rounded-full bg-muted" />
                  <div className="h-5 w-20 animate-pulse rounded bg-muted" />
                </div>
              </div>
              <div className="flex items-center justify-between border-t border-border/50 pt-3">
                <div className="h-3 w-24 animate-pulse rounded bg-muted" />
                <span className="text-[10px] font-medium text-muted-foreground">
                  Waiting for next repo…
                </span>
              </div>
            </Card>
          )}

          {!syncInFlight && repos.length === 0 && (
            <Card className="col-span-full p-10 text-center">
              <p className="text-xs text-muted-foreground">
                No repositories match the current filter. Click <strong>Sync Repos</strong> to fetch
                live data from GitHub.
              </p>
            </Card>
          )}
        </div>
      </div>
    </div>
  )
}
