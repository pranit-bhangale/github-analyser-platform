import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { AlertCircle, ArrowRight, CheckCircle2, Loader2, ShieldCheck } from 'lucide-react'
import { AuthShell } from '@/components/layout/AuthShell'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { useAuth } from '@/contexts/AuthContext'
import { getGitHubLoginUrl } from '@/lib/auth/api-client'
import { resolveAuthError } from '@/lib/auth/types'

type CallbackPhase = 'verifying' | 'success' | 'error'

export function AuthCallbackPage() {
  const navigate = useNavigate()
  const { checkSession, user } = useAuth()
  const [phase, setPhase] = useState<CallbackPhase>('verifying')
  const [errorCode, setErrorCode] = useState<string | null>(null)
  const startedRef = useRef(false)
  const redirectTimerRef = useRef<number | null>(null)

  useEffect(() => {
    if (startedRef.current) return
    startedRef.current = true

    const verify = async () => {
      const result = await checkSession({ silent: true })
      if (result.ok) {
        setPhase('success')
        redirectTimerRef.current = window.setTimeout(() => {
          navigate('/dashboard', { replace: true })
        }, 900)
      } else {
        setPhase('error')
        setErrorCode(result.errorCode ?? 'cookie_blocked')
      }
    }

    void verify()

    return () => {
      if (redirectTimerRef.current !== null) {
        window.clearTimeout(redirectTimerRef.current)
      }
    }
  }, [checkSession, navigate])

  const errorInfo = resolveAuthError(errorCode)

  return (
    <AuthShell
      title={
        phase === 'success'
          ? 'Authentication successful'
          : phase === 'error'
            ? 'Session verification failed'
            : 'Completing sign-in'
      }
      subtitle="Validating HttpOnly session cookies issued by repo-engine"
    >
      {phase === 'verifying' && (
        <div className="space-y-4">
          <div className="flex flex-col items-center gap-3 py-4 text-center">
            <div className="flex size-12 items-center justify-center rounded-2xl border border-blue-500/20 bg-blue-500/10 text-blue-600 dark:text-blue-400">
              <Loader2 className="size-6 animate-spin" />
            </div>
            <div className="space-y-1">
              <p className="text-sm font-semibold text-foreground">Verifying OAuth2 session…</p>
              <p className="text-xs text-muted-foreground">
                Calling <code className="font-mono text-[11px]">GET /api/v1/auth/me</code> with
                credentials included.
              </p>
            </div>
          </div>

          <div className="space-y-2 rounded-xl border border-border bg-muted/20 p-3 text-xs">
            <StepRow label="GitHub OAuth2 callback received" done />
            <StepRow label="Validating access & refresh cookies" active />
            <StepRow label="Loading user profile & ROLE_USER" />
          </div>
        </div>
      )}

      {phase === 'success' && (
        <div className="space-y-4">
          <div className="flex flex-col items-center gap-3 py-3 text-center">
            <div className="flex size-12 items-center justify-center rounded-2xl border border-emerald-500/20 bg-emerald-500/10 text-emerald-600 dark:text-emerald-400">
              <CheckCircle2 className="size-6" />
            </div>
            <div className="space-y-1">
              <div className="flex items-center justify-center gap-2">
                <p className="text-sm font-semibold text-foreground">Signed in as {user?.displayName ?? 'User'}</p>
                <Badge variant="success" className="px-1.5 py-0 text-[10px]">
                  Verified
                </Badge>
              </div>
              {user && (
                <p className="font-mono text-[11px] text-muted-foreground">@{user.githubUsername}</p>
              )}
            </div>
          </div>

          {user && (
            <div className="flex items-center justify-between rounded-lg border border-border bg-muted/20 p-3 text-xs">
              <div className="flex items-center gap-2.5">
                {user.avatarUrl ? (
                  <img
                    src={user.avatarUrl}
                    alt={user.githubUsername}
                    className="size-8 rounded-full border border-border object-cover"
                  />
                ) : (
                  <div className="flex size-8 items-center justify-center rounded-full bg-primary text-xs font-bold text-primary-foreground">
                    {user.displayName.slice(0, 1).toUpperCase()}
                  </div>
                )}
                <div>
                  <p className="font-semibold text-foreground">{user.displayName}</p>
                  <p className="font-mono text-[10px] text-muted-foreground">{user.id}</p>
                </div>
              </div>
              <Badge variant="info" className="text-[10px]">
                <ShieldCheck className="size-3" />
                {user.role}
              </Badge>
            </div>
          )}

          <Button
            size="lg"
            className="w-full"
            onClick={() => navigate('/dashboard', { replace: true })}
          >
            <span>Go to Control Plane</span>
            <ArrowRight className="size-4" />
          </Button>
        </div>
      )}

      {phase === 'error' && errorInfo && (
        <div className="space-y-4">
          <div className="flex items-start gap-2.5 rounded-lg border border-red-500/20 bg-red-500/10 p-3 text-xs text-red-600 dark:text-red-400">
            <AlertCircle className="mt-0.5 size-4 shrink-0" />
            <div className="space-y-1">
              <div className="flex items-center gap-2 font-semibold">
                <span>{errorInfo.title}</span>
                <span className="rounded-full border border-red-500/20 px-1.5 py-0 font-mono text-[9px]">
                  {errorInfo.code}
                </span>
              </div>
              <p className="text-[11px] opacity-90">{errorInfo.description}</p>
            </div>
          </div>

          <div className="space-y-1.5 rounded-xl border border-border bg-muted/20 p-3">
            <p className="text-[10px] font-semibold uppercase tracking-wider text-muted-foreground">
              What to check
            </p>
            <ul className="space-y-1 text-[11px] text-muted-foreground">
              {errorInfo.hints.map((hint) => (
                <li key={hint} className="flex items-start gap-2">
                  <span className="mt-1.5 size-1 shrink-0 rounded-full bg-muted-foreground/60" />
                  <span>{hint}</span>
                </li>
              ))}
            </ul>
          </div>

          <div className="flex flex-col gap-2 sm:flex-row">
            <Button
              size="lg"
              className="flex-1"
              onClick={() => window.location.assign(getGitHubLoginUrl())}
            >
              Retry GitHub Sign In
            </Button>
            <Link to={`/auth/failure?error=${encodeURIComponent(errorInfo.code)}`} className="flex-1">
              <Button variant="outline" size="lg" className="w-full">
                View Details
              </Button>
            </Link>
          </div>
        </div>
      )}
    </AuthShell>
  )
}

function StepRow({ label, done, active }: { label: string; done?: boolean; active?: boolean }) {
  return (
    <div className="flex items-center gap-2">
      {done ? (
        <CheckCircle2 className="size-3.5 shrink-0 text-emerald-500" />
      ) : active ? (
        <Loader2 className="size-3.5 shrink-0 animate-spin text-blue-500" />
      ) : (
        <span className="size-3.5 shrink-0 rounded-full border border-border" />
      )}
      <span className={done || active ? 'font-medium text-foreground' : 'text-muted-foreground'}>
        {label}
      </span>
    </div>
  )
}
