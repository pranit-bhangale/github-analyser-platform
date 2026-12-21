import { GitBranch } from 'lucide-react'
import { cn } from '@/lib/utils'

interface LogoProps {
  size?: 'sm' | 'md' | 'lg'
  className?: string
}

const SIZE_CLASSES = {
  sm: { box: 'size-7 rounded-[10px]', icon: 'size-3.5' },
  md: { box: 'size-9 rounded-[12px]', icon: 'size-4' },
  lg: { box: 'size-11 rounded-[14px]', icon: 'size-5' },
} as const

export function Logo({ size = 'md', className }: LogoProps) {
  const styles = SIZE_CLASSES[size]
  return (
    <div
      className={cn(
        'flex shrink-0 items-center justify-center border border-border/80 bg-secondary text-foreground shadow-xs transition-transform duration-200 hover:scale-105 dark:bg-zinc-800',
        styles.box,
        className,
      )}
    >
      <GitBranch className={styles.icon} />
    </div>
  )
}
