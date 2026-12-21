import type { ReactNode } from 'react'
import { Logo } from '@/components/ui/logo'
import { ThemeToggle } from '@/components/ui/theme-toggle'

interface AuthShellProps {
  title: string
  subtitle: string
  children: ReactNode
  footer?: ReactNode
}

export function AuthShell({ title, subtitle, children, footer }: AuthShellProps) {
  return (
    <div className="relative flex min-h-screen w-full items-center justify-center overflow-hidden bg-background p-4 text-foreground antialiased font-sans">
      {/* Subtle monochrome + purple ambient corner orbs */}
      <div className="pointer-events-none absolute -top-40 -left-40 size-96 rounded-full bg-primary/10 blur-3xl" />
      <div className="pointer-events-none absolute -right-40 -bottom-40 size-96 rounded-full bg-purple-500/10 blur-3xl" />

      <div className="fixed top-4 right-4 z-20">
        <ThemeToggle />
      </div>

      <div className="relative z-10 w-full max-w-md space-y-5 animate-in fade-in zoom-in-95 duration-200">
        <div className="flex flex-col items-center text-center">
          <Logo size="lg" className="mb-3" />
          <h1 className="text-xl font-bold tracking-tight text-foreground">{title}</h1>
          <p className="mt-1 text-xs text-muted-foreground">{subtitle}</p>
        </div>

        <div className="rounded-2xl border border-border bg-card/95 p-6 shadow-2xl backdrop-blur-md">
          {children}
        </div>

        {footer && <div className="text-center text-[11px] text-muted-foreground">{footer}</div>}
      </div>
    </div>
  )
}
