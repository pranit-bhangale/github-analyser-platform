export interface AuthUser {
  id: string
  githubId: number
  githubUsername: string
  displayName: string
  avatarUrl: string | null
  role: string
}

export type AuthStatus = 'loading' | 'authenticated' | 'unauthenticated'

export interface AuthActivityEntry {
  id: string
  method: 'GET' | 'POST'
  endpoint: string
  status: number | null
  outcome: 'success' | 'refreshed' | 'unauthorized' | 'error'
  detail: string
  durationMs: number
  timestamp: string
}

export interface AuthErrorInfo {
  code: string
  title: string
  description: string
  hints: string[]
}

const ERROR_CATALOG: Record<string, Omit<AuthErrorInfo, 'code'>> = {
  oauth2: {
    title: 'GitHub sign-in could not be completed',
    description:
      'The OAuth2 handshake with GitHub failed or was interrupted before a session could be issued.',
    hints: [
      'Confirm you approved the GitHub OAuth prompt and returned directly to this app.',
      'Check that third-party or SameSite cookies are not blocked by your browser.',
      'Verify the backend OAuth2 client ID, secret, and callback URL configuration.',
    ],
  },
  access_denied: {
    title: 'GitHub authorization was canceled',
    description: 'You declined or canceled access on the GitHub consent screen.',
    hints: [
      'Click "Retry GitHub Sign In" when you are ready to grant read:user access.',
      'Repo Pilot only requests your basic GitHub profile identity and assigns the USER role.',
    ],
  },
  account_disabled: {
    title: 'Account is disabled',
    description: 'Your account exists in Repo Pilot but is currently disabled by an administrator.',
    hints: [
      'Contact your platform administrator to re-enable your account before signing in again.',
    ],
  },
  session_expired: {
    title: 'Session expired',
    description:
      'Both your short-lived access token and refresh token have expired or were revoked.',
    hints: [
      'Sign in with GitHub again to issue a fresh HttpOnly cookie session pair.',
      'If you signed out on another device, all active tokens were intentionally invalidated.',
    ],
  },
  cookie_blocked: {
    title: 'Session cookie was not accepted',
    description:
      'GitHub OAuth2 succeeded, but the browser did not send back the HttpOnly session cookie.',
    hints: [
      'In local HTTP development, ensure backend COOKIE_SECURE=false.',
      'Use http://localhost:3000 (not 127.0.0.1) so cookie origin matches CORS_ALLOWED_ORIGINS.',
      'Make sure browser extensions are not stripping localhost cookies.',
    ],
  },
  network_error: {
    title: 'Unable to reach authentication server',
    description: 'The frontend could not connect to the Repo Pilot backend API.',
    hints: [
      'Confirm repo-engine is running on port 8080 (or check VITE_API_PROXY_TARGET).',
      'Check CORS configuration and server logs for startup errors.',
    ],
  },
}

export function resolveAuthError(rawCode: string | null | undefined): AuthErrorInfo | null {
  if (!rawCode) return null
  const code = rawCode.trim().toLowerCase()
  const entry = ERROR_CATALOG[code] ?? ERROR_CATALOG.oauth2
  return { code, ...entry }
}
