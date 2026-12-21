import { useEffect } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import {
  AlertCircle,
  CheckCircle2,
} from 'lucide-react'
import { AuthShell } from '@/components/layout/AuthShell'
import { Button } from '@/components/ui/button'
import { GitHubIcon } from '@/components/ui/github-icon'
import { useAuth } from '@/contexts/AuthContext'
import { getGitHubLoginUrl } from '@/lib/auth/api-client'
import { resolveAuthError } from '@/lib/auth/types'

export function LoginPage() {
  const [searchParams] = useSearchParams()
  const { sessionNotice, clearSessionNotice } = useAuth()

  const errorCode = searchParams.get('error') ?? sessionNotice
  const errorInfo = resolveAuthError(errorCode)
  const loggedOut = searchParams.get('logged_out') === '1'

  useEffect(() => {
    if (searchParams.get('error') && sessionNotice) {
      clearSessionNotice()
    }
  }, [searchParams, sessionNotice, clearSessionNotice])

  const handleGitHubLogin = () => {
    clearSessionNotice()
    window.location.assign(getGitHubLoginUrl())
  }

  return (
    <AuthShell
      title="Repo Pilot"
      subtitle="GitHub repository analysis platform"
      footer={
        <div className="flex items-center justify-center gap-2">
          <span className="text-border">•</span>
          <Link to="/auth/failure?error=oauth2" className="hover:text-foreground underline-offset-4 hover:underline">
            Sign-in help
          </Link>
        </div>
      }
    >
      <div className="space-y-5">
        {errorInfo && (
          <div className="flex items-start gap-2.5 rounded-lg border border-red-500/20 bg-red-500/10 p-3 text-xs text-red-600 dark:text-red-400">
            <AlertCircle className="mt-0.5 size-4 shrink-0" />
            <div className="space-y-1">
              <div className="flex items-center gap-2 font-semibold">
                <span>{errorInfo.title}</span>
                <span className="rounded-full border border-red-500/20 bg-red-500/10 px-1.5 py-0 font-mono text-[9px]">
                  {errorInfo.code}
                </span>
              </div>
              <p className="text-[11px] opacity-90">{errorInfo.description}</p>
            </div>
          </div>
        )}

        {loggedOut && !errorInfo && (
          <div className="flex items-center gap-2 rounded-lg border border-emerald-500/20 bg-emerald-500/10 p-3 text-xs font-medium text-emerald-600 dark:text-emerald-400">
            <CheckCircle2 className="size-4 shrink-0" />
            <span>Signed out.</span>
          </div>
        )}

        <div className="space-y-2 text-center">
          <div className="flex items-center justify-center">
            <span className="text-xs font-semibold text-foreground">Authenticate with GitHub</span>
          </div>
          <p className="text-[11px] leading-relaxed text-muted-foreground">
            Sign in using your GitHub account.
          </p>
        </div>

        <Button
          size="lg"
          className="w-full gap-2 font-semibold"
          onClick={handleGitHubLogin}
        >
          <GitHubIcon className="size-4" />
          <span>Continue with GitHub</span>
        </Button>
      </div>
    </AuthShell>
  )
}
