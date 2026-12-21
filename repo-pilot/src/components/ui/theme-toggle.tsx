import { useEffect, useState } from 'react'
import { Moon, Sun } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'

function getInitialIsDark(): boolean {
  if (typeof document === 'undefined') return false
  return document.documentElement.classList.contains('dark')
}

export function ThemeToggle({ className }: { className?: string }) {
  const [isDark, setIsDark] = useState(getInitialIsDark)

  useEffect(() => {
    const root = document.documentElement
    if (isDark) {
      root.classList.add('dark')
      localStorage.setItem('theme', 'dark')
    } else {
      root.classList.remove('dark')
      localStorage.setItem('theme', 'light')
    }
  }, [isDark])

  return (
    <Button
      variant="outline"
      size="icon-sm"
      onClick={() => setIsDark((prev) => !prev)}
      aria-label={isDark ? 'Switch to light mode' : 'Switch to dark mode'}
      className={cn('active:scale-95', className)}
    >
      {isDark ? (
        <Sun className="size-3.5 text-amber-400" />
      ) : (
        <Moon className="size-3.5 text-muted-foreground" />
      )}
    </Button>
  )
}
