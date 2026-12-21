import { Link, useSearchParams } from 'react-router-dom'
import { AlertTriangle, ArrowLeft, RefreshCw } from 'lucide-react'
import { AuthShell } from '@/components/layout/AuthShell'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { GitHubIcon } from '@/components/ui/github-icon'
import { getGitHubLoginUrl } from '@/lib/auth/api-client'
import { resolveAuthError } from '@/lib/auth/types'

export function AuthFailurePage() {
  const [searchParams] = useSearchParams()
  const rawError = searchParams.get('error') ?? 'oauth2'
  const detail = searchParams.get('message')
  const errorInfo = resolveAuthError(rawError)!

  return (
    <AuthShell
      title="Authentication failed"
      subtitle="We could not establish a verified GitHub session"
    >
      <div className="space-y-5">
        <div className="flex flex-col items-center gap-3 text-center">
          <div className="flex size-12 items-center justify-center rounded-2xl border border-red-500/20 bg-red-500/10 text-red-600 dark:text-red-400">
            <AlertTriangle className="size-6" />
          </div>
          <div className="space-y-1.5">
            <Badge variant="destructive" className="font-mono text-[10px]">
              error: {errorInfo.code}
            </Badge>
            <h2 className="text-sm font-semibold text-foreground">{errorInfo.title}</h2>
            <p className="text-xs text-muted-foreground">{detail || errorInfo.description}</p>
          </div>
        </div>

        <div className="space-y-2 rounded-xl border border-border bg-muted/20 p-3.5">
          <p className="text-[10px] font-semibold uppercase tracking-wider text-muted-foreground">
            Troubleshooting Checklist
          </p>
          <ul className="space-y-1.5 text-[11px] text-muted-foreground">
            {errorInfo.hints.map((hint) => (
              <li key={hint} className="flex items-start gap-2">
                <RefreshCw className="mt-0.5 size-3 shrink-0 text-muted-foreground/70" />
                <span>{hint}</span>
              </li>
            ))}
          </ul>
        </div>

        <div className="flex flex-col gap-2">
          <Button
            size="lg"
            className="w-full gap-2 font-semibold"
            onClick={() => window.location.assign(getGitHubLoginUrl())}
          >
            <GitHubIcon className="size-4" />
            <span>Retry GitHub Sign In</span>
          </Button>
          <Link to="/login">
            <Button variant="outline" size="lg" className="w-full gap-2">
              <ArrowLeft className="size-3.5" />
              <span>Back to Sign In</span>
            </Button>
          </Link>
        </div>
      </div>
    </AuthShell>
  )
}
