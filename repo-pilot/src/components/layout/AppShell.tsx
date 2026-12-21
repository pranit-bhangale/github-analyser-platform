import { useEffect, useRef, useState } from 'react'
import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import {
  ChevronDown,
  Command,
  LayoutDashboard,
  LogOut,
  Menu,
  RefreshCw,
  Search,
  ShieldCheck,
  X,
} from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Logo } from '@/components/ui/logo'
import { Modal } from '@/components/ui/modal'
import { ThemeToggle } from '@/components/ui/theme-toggle'
import { useAuth } from '@/contexts/AuthContext'
import { cn } from '@/lib/utils'

const NAV_ITEMS = [
  { to: '/dashboard', label: 'Overview', icon: LayoutDashboard },
]

export function AppShell() {
  const navigate = useNavigate()
  const { user, signOut, signOutAll, manualRefresh, isRefreshing } = useAuth()
  const [collapsed, setCollapsed] = useState(false)
  const [mobileOpen, setMobileOpen] = useState(false)
  const [menuOpen, setMenuOpen] = useState(false)
  const [paletteOpen, setPaletteOpen] = useState(false)
  const [paletteQuery, setPaletteQuery] = useState('')
  const menuRef = useRef<HTMLDivElement | null>(null)

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault()
        setPaletteOpen((prev) => !prev)
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [])

  useEffect(() => {
    if (!menuOpen) return
    const onClickOutside = (event: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(event.target as Node)) {
        setMenuOpen(false)
      }
    }
    document.addEventListener('mousedown', onClickOutside)
    return () => document.removeEventListener('mousedown', onClickOutside)
  }, [menuOpen])

  const handleSignOut = async () => {
    setMenuOpen(false)
    await signOut()
    navigate('/login?logged_out=1', { replace: true })
  }

  const handleSignOutAll = async () => {
    setMenuOpen(false)
    await signOutAll()
    navigate('/login?logged_out=1', { replace: true })
  }

  const paletteActions = [
    { label: 'Go to Overview', shortcut: 'G O', run: () => navigate('/dashboard') },
    { label: 'Rotate Refresh Token', shortcut: 'R', run: () => void manualRefresh() },
    { label: 'Sign Out Current Session', shortcut: 'L', run: () => void handleSignOut() },
    { label: 'Sign Out All Devices', shortcut: '⇧L', run: () => void handleSignOutAll() },
  ].filter((action) => action.label.toLowerCase().includes(paletteQuery.trim().toLowerCase()))

  const sidebarContent = (isCollapsed: boolean, onNavigate?: () => void) => (
    <div className="flex h-full flex-col">
      <button
        type="button"
        onClick={() => (onNavigate ? onNavigate() : setCollapsed((prev) => !prev))}
        className={cn(
          'flex h-14 shrink-0 items-center gap-2.5 border-b border-border/60 px-4 text-left transition-colors hover:bg-accent/40',
          isCollapsed && 'justify-center px-2',
        )}
        title={isCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
      >
        <Logo size="sm" />
        {!isCollapsed && (
          <div className="min-w-0">
            <p className="truncate text-xs font-bold tracking-tight text-foreground">Repo Pilot</p>
            <p className="truncate text-[10px] text-muted-foreground">Control Plane</p>
          </div>
        )}
      </button>

      <nav className="flex-1 space-y-4 overflow-y-auto p-3">
        <div className="space-y-1">
          {!isCollapsed && (
            <p className="px-2 pb-1 text-[10px] font-semibold uppercase tracking-wider text-muted-foreground/80">
              Platform
            </p>
          )}
          {NAV_ITEMS.map(({ to, label, icon: Icon }) => (
            <NavLink
              key={to}
              to={to}
              onClick={onNavigate}
              className={({ isActive }) =>
                cn(
                  'flex items-center rounded-xl border border-transparent text-xs font-medium transition-all',
                  isCollapsed ? 'justify-center p-2.5' : 'gap-2.5 px-3 py-2',
                  isActive
                    ? 'border-primary/20 bg-primary/10 font-semibold text-primary shadow-xs'
                    : 'text-muted-foreground hover:bg-accent hover:text-foreground',
                )
              }
            >
              <Icon className="size-4 shrink-0" />
              {!isCollapsed && <span>{label}</span>}
            </NavLink>
          ))}
        </div>
      </nav>

      <div className="shrink-0 border-t border-border/60 p-2 text-[11px] text-muted-foreground">
        {!isCollapsed ? (
          <div className="flex items-center justify-between px-2 py-1">
            <span className="flex items-center gap-1.5">
              <span className="size-1.5 animate-pulse rounded-full bg-emerald-500" />
              <span>HttpOnly Auth</span>
            </span>
            <Badge variant="secondary" className="px-1.5 py-0 text-[9px]">
              {user?.role ?? 'USER'}
            </Badge>
          </div>
        ) : (
          <div className="flex justify-center py-1">
            <span className="size-2 animate-pulse rounded-full bg-emerald-500" />
          </div>
        )}
      </div>
    </div>
  )

  return (
    <div className="flex h-screen w-full overflow-hidden bg-background text-foreground antialiased font-sans">
      {/* Desktop collapsible sidebar */}
      <aside
        className={cn(
          'z-30 hidden shrink-0 select-none border-r border-border/70 bg-card/95 backdrop-blur-md transition-all duration-200 md:block',
          collapsed ? 'w-16' : 'w-72',
        )}
      >
        {sidebarContent(collapsed)}
      </aside>

      {/* Mobile drawer overlay */}
      {mobileOpen && (
        <div
          className="fixed inset-0 z-50 flex bg-black/50 backdrop-blur-xs animate-in fade-in duration-150 md:hidden"
          onClick={() => setMobileOpen(false)}
        >
          <aside
            className="relative h-full w-72 border-r border-border bg-card shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <Button
              variant="ghost"
              size="icon-xs"
              onClick={() => setMobileOpen(false)}
              className="absolute top-3 right-2 z-10 rounded-md p-1.5"
              aria-label="Close navigation menu"
            >
              <X className="size-3.5" />
            </Button>
            {sidebarContent(false, () => setMobileOpen(false))}
          </aside>
        </div>
      )}

      {/* Main column */}
      <div className="flex min-w-0 flex-1 flex-col overflow-hidden">
        <header className="z-40 flex h-14 shrink-0 items-center justify-between gap-2 border-b border-border/70 bg-card/80 px-3 backdrop-blur-md sm:px-4">
          <div className="flex min-w-0 flex-1 items-center gap-2">
            <Button
              variant="ghost"
              size="icon-sm"
              className="md:hidden"
              onClick={() => setMobileOpen(true)}
              aria-label="Open navigation menu"
            >
              <Menu className="size-4" />
            </Button>
            <div className="flex size-6 shrink-0 items-center justify-center rounded-lg bg-primary text-primary-foreground md:hidden">
              <ShieldCheck className="size-3.5" />
            </div>
          </div>

          <Button
            variant="outline"
            size="sm"
            onClick={() => setPaletteOpen(true)}
            className="hidden shrink-0 gap-2 text-xs text-muted-foreground sm:inline-flex"
          >
            <Command className="size-3" />
            <span>Commands</span>
            <kbd className="rounded border border-border bg-muted px-1 font-mono text-[9px]">
              ⌘K
            </kbd>
          </Button>

          <div className="flex flex-1 items-center justify-end gap-1.5">
            <Button
              variant="ghost"
              size="icon-sm"
              onClick={() => void manualRefresh()}
              disabled={isRefreshing}
              aria-label="Rotate refresh token"
              title="Rotate refresh token"
            >
              <RefreshCw className={cn('size-3.5', isRefreshing && 'animate-spin')} />
            </Button>
            <ThemeToggle />
            <div className="mx-1 h-4 w-px bg-border/80" />

            <div className="relative" ref={menuRef}>
              <button
                type="button"
                onClick={() => setMenuOpen((prev) => !prev)}
                className="flex items-center gap-2 rounded-full border border-border/70 bg-background/80 p-1 pr-2.5 text-xs transition-colors hover:bg-accent"
              >
                {user?.avatarUrl ? (
                  <img
                    src={user.avatarUrl}
                    alt={user.githubUsername}
                    className="size-6 rounded-full border border-border object-cover"
                  />
                ) : (
                  <div className="flex size-6 items-center justify-center rounded-full bg-primary text-[11px] font-bold text-primary-foreground">
                    {(user?.displayName ?? 'U').slice(0, 1).toUpperCase()}
                  </div>
                )}
                <span className="hidden max-w-28 truncate font-medium text-foreground sm:inline">
                  {user?.githubUsername ?? 'Account'}
                </span>
                <ChevronDown className="size-3 text-muted-foreground" />
              </button>

              {menuOpen && (
                <div className="absolute right-0 z-50 mt-2 w-56 rounded-xl border border-border bg-card p-1.5 shadow-2xl animate-in fade-in zoom-in-95 duration-150">
                  <div className="border-b border-border px-3 py-2">
                    <p className="truncate text-xs font-semibold text-foreground">
                      {user?.displayName}
                    </p>
                    <p className="truncate font-mono text-[10px] text-muted-foreground">
                      @{user?.githubUsername}
                    </p>
                  </div>
                  <div className="py-1">
                    <button
                      type="button"
                      onClick={() => void handleSignOut()}
                      className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-xs text-foreground transition-colors hover:bg-accent"
                    >
                      <LogOut className="size-3.5 text-muted-foreground" />
                      <span>Sign out</span>
                    </button>
                    <button
                      type="button"
                      onClick={() => void handleSignOutAll()}
                      className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-xs text-red-600 transition-colors hover:bg-red-500/10 dark:text-red-400"
                    >
                      <LogOut className="size-3.5" />
                      <span>Sign out all devices</span>
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        </header>

        <main className="relative flex-1 overflow-hidden">
          <div className="h-full overflow-y-auto">
            <div className="mx-auto max-w-7xl space-y-6 p-4 sm:p-6 lg:p-8">
              <Outlet />
            </div>
          </div>
        </main>
      </div>

      <Modal
        open={paletteOpen}
        onClose={() => {
          setPaletteOpen(false)
          setPaletteQuery('')
        }}
        title="Command Palette"
        description="Jump to views or trigger session security actions."
        maxWidth="md"
      >
        <div className="space-y-3">
          <div className="relative">
            <Search className="pointer-events-none absolute top-1/2 left-3 size-3.5 -translate-y-1/2 text-muted-foreground" />
            <Input
              autoFocus
              value={paletteQuery}
              onChange={(e) => setPaletteQuery(e.target.value)}
              placeholder="Search commands…"
              className="pl-9 text-xs"
            />
          </div>
          <div className="max-h-72 space-y-1 overflow-y-auto">
            {paletteActions.length === 0 ? (
              <p className="py-6 text-center text-xs text-muted-foreground">No matching commands.</p>
            ) : (
              paletteActions.map((action) => (
                <button
                  key={action.label}
                  type="button"
                  onClick={() => {
                    setPaletteOpen(false)
                    setPaletteQuery('')
                    action.run()
                  }}
                  className="flex w-full items-center justify-between rounded-lg px-3 py-2.5 text-left text-xs font-medium text-foreground transition-colors hover:bg-accent"
                >
                  <span>{action.label}</span>
                  <kbd className="rounded border border-border bg-muted px-1.5 py-0.5 font-mono text-[9px] text-muted-foreground">
                    {action.shortcut}
                  </kbd>
                </button>
              ))
            )}
          </div>
        </div>
      </Modal>
    </div>
  )
}
