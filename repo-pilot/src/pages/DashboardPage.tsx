import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  CheckCircle2,
  RefreshCw,
  ShieldCheck,
  UserCheck,
} from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { useAuth } from '@/contexts/AuthContext'
import { cn } from '@/lib/utils'

function formatTime(date: Date | null): string {
  if (!date) return '—'
  return date.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })
}

export function DashboardPage() {
  const navigate = useNavigate()
  const {
    user,
    lastVerifiedAt,
    isRefreshing,
    checkSession,
    manualRefresh,
  } = useAuth()
  const [banner, setBanner] = useState<{ kind: 'success' | 'error'; text: string } | null>(null)
  const [isVerifying, setIsVerifying] = useState(false)

  useEffect(() => {
    if (!banner) return
    const timer = window.setTimeout(() => setBanner(null), 2500)
    return () => window.clearTimeout(timer)
  }, [banner])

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
        setBanner({ kind: 'success', text: 'verified active session.' })
      } else {
        setBanner({ kind: 'error', text: 'Session verification failed. Please sign in again.' })
      }
    } finally {
      setIsVerifying(false)
    }
  }

  return (
    <div className="space-y-6">
      {/* Page Header */}
      <div className="flex flex-col justify-between gap-4 border-b border-border pb-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-foreground">Overview</h1>
          <p className="mt-0.5 text-xs text-muted-foreground">
            Authenticated GitHub OAuth2 session.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Button variant="outline" size="sm" onClick={() => void handleVerifyMe()} disabled={isVerifying}>
            <CheckCircle2 className={cn('size-3.5', isVerifying && 'animate-spin')} />
            <span>Verify /me</span>
          </Button>
          <Button variant="default" size="sm" onClick={() => void handleRotate()} disabled={isRefreshing}>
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
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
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
      </div>
    </div>
  )
}
