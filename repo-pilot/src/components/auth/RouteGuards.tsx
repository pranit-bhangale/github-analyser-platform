import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { Loader2 } from 'lucide-react'
import { Logo } from '@/components/ui/logo'
import { useAuth } from '@/contexts/AuthContext'

function LoadingSplash() {
  return (
    <div className="flex h-screen w-full flex-col items-center justify-center gap-3 bg-background text-foreground antialiased font-sans">
      <Logo size="md" />
      <div className="flex items-center gap-2 text-xs text-muted-foreground">
        <Loader2 className="size-3.5 animate-spin" />
        <span>Verifying session…</span>
      </div>
    </div>
  )
}

export function ProtectedRoute() {
  const { status, sessionNotice } = useAuth()
  const location = useLocation()

  if (status === 'loading') {
    return <LoadingSplash />
  }

  if (status !== 'authenticated') {
    const query = sessionNotice ? `?error=${encodeURIComponent(sessionNotice)}` : ''
    return <Navigate to={`/login${query}`} state={{ from: location }} replace />
  }

  return <Outlet />
}

export function PublicOnlyRoute() {
  const { status } = useAuth()

  if (status === 'loading') {
    return <LoadingSplash />
  }

  if (status === 'authenticated') {
    return <Navigate to="/dashboard" replace />
  }

  return <Outlet />
}
