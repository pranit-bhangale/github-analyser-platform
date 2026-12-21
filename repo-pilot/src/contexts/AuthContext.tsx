import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react'
import {
  ApiError,
  setActivityListener,
  setSessionExpiredListener,
} from '@/lib/auth/api-client'
import {
  fetchCurrentUser,
  logoutAllSessions,
  logoutCurrentSession,
  rotateRefreshToken,
} from '@/lib/auth/auth-api'
import type { AuthActivityEntry, AuthStatus, AuthUser } from '@/lib/auth/types'

interface AuthContextValue {
  user: AuthUser | null
  status: AuthStatus
  isRefreshing: boolean
  lastVerifiedAt: Date | null
  lastRotatedAt: Date | null
  sessionNotice: string | null
  activity: AuthActivityEntry[]
  checkSession: (options?: {
    silent?: boolean
    skipAuthRefresh?: boolean
  }) => Promise<{ ok: boolean; errorCode?: string }>
  manualRefresh: () => Promise<boolean>
  signOut: () => Promise<void>
  signOutAll: () => Promise<void>
  clearActivity: () => void
  clearSessionNotice: () => void
}

const AuthContext = createContext<AuthContextValue | null>(null)
const MAX_ACTIVITY_ITEMS = 25
const REVALIDATE_AFTER_HIDDEN_MS = 5 * 60 * 1000

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null)
  const [status, setStatus] = useState<AuthStatus>('loading')
  const [isRefreshing, setIsRefreshing] = useState(false)
  const [lastVerifiedAt, setLastVerifiedAt] = useState<Date | null>(null)
  const [lastRotatedAt, setLastRotatedAt] = useState<Date | null>(null)
  const [sessionNotice, setSessionNotice] = useState<string | null>(null)
  const [activity, setActivity] = useState<AuthActivityEntry[]>([])
  const hiddenAtRef = useRef<number | null>(null)
  const didHydrateRef = useRef(false)

  useEffect(() => {
    setActivityListener((entry) => {
      setActivity((prev) => [entry, ...prev].slice(0, MAX_ACTIVITY_ITEMS))
      if (entry.outcome === 'refreshed') {
        setLastRotatedAt(new Date(entry.timestamp))
      }
    })
    setSessionExpiredListener((reason) => {
      setUser(null)
      setStatus('unauthenticated')
      setSessionNotice(reason)
    })

    return () => {
      setActivityListener(null)
      setSessionExpiredListener(null)
    }
  }, [])

  const checkSession = useCallback(
    async (options?: {
      silent?: boolean
      skipAuthRefresh?: boolean
    }): Promise<{ ok: boolean; errorCode?: string }> => {
      if (!options?.silent) {
        setStatus((prev) => (prev === 'authenticated' ? prev : 'loading'))
      }
      try {
        const profile = await fetchCurrentUser({
          suppressSessionExpiredEvent: true,
          skipAuthRefresh: options?.skipAuthRefresh ?? false,
        })
        setUser(profile)
        setStatus('authenticated')
        setLastVerifiedAt(new Date())
        setSessionNotice(null)
        return { ok: true }
      } catch (err) {
        setUser(null)
        setStatus('unauthenticated')
        if (err instanceof ApiError && err.status === 401) {
          return { ok: false, errorCode: 'cookie_blocked' }
        }
        return { ok: false, errorCode: 'network_error' }
      }
    },
    [],
  )

  useEffect(() => {
    if (didHydrateRef.current) return
    didHydrateRef.current = true
    void checkSession({ silent: true })
  }, [checkSession])

  // Quietly re-verify session after tab stays hidden for > 5 minutes.
  useEffect(() => {
    const onVisibilityChange = () => {
      if (document.visibilityState === 'hidden') {
        hiddenAtRef.current = Date.now()
        return
      }
      if (
        status === 'authenticated' &&
        hiddenAtRef.current &&
        Date.now() - hiddenAtRef.current > REVALIDATE_AFTER_HIDDEN_MS
      ) {
        void checkSession({ silent: true })
      }
      hiddenAtRef.current = null
    }
    document.addEventListener('visibilitychange', onVisibilityChange)
    return () => document.removeEventListener('visibilitychange', onVisibilityChange)
  }, [status, checkSession])

  const manualRefresh = useCallback(async (): Promise<boolean> => {
    setIsRefreshing(true)
    try {
      const ok = await rotateRefreshToken()
      if (!ok) {
        setUser(null)
        setStatus('unauthenticated')
        setSessionNotice('session_expired')
        return false
      }
      const result = await checkSession({ silent: true, skipAuthRefresh: true })
      return result.ok
    } finally {
      setIsRefreshing(false)
    }
  }, [checkSession])

  const signOut = useCallback(async () => {
    try {
      await logoutCurrentSession()
    } finally {
      setUser(null)
      setStatus('unauthenticated')
      setLastVerifiedAt(null)
      setSessionNotice(null)
    }
  }, [])

  const signOutAll = useCallback(async () => {
    try {
      await logoutAllSessions()
    } finally {
      setUser(null)
      setStatus('unauthenticated')
      setLastVerifiedAt(null)
      setSessionNotice(null)
    }
  }, [])

  const clearActivity = useCallback(() => setActivity([]), [])
  const clearSessionNotice = useCallback(() => setSessionNotice(null), [])

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      status,
      isRefreshing,
      lastVerifiedAt,
      lastRotatedAt,
      sessionNotice,
      activity,
      checkSession,
      manualRefresh,
      signOut,
      signOutAll,
      clearActivity,
      clearSessionNotice,
    }),
    [
      user,
      status,
      isRefreshing,
      lastVerifiedAt,
      lastRotatedAt,
      sessionNotice,
      activity,
      checkSession,
      manualRefresh,
      signOut,
      signOutAll,
      clearActivity,
      clearSessionNotice,
    ],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext)
  if (!context) {
    throw new Error('useAuth must be used inside <AuthProvider>')
  }
  return context
}
