import { apiFetch, apiJson, performTokenRefresh } from '@/lib/auth/api-client'
import type { AuthUser } from '@/lib/auth/types'

export async function fetchCurrentUser(options?: {
  suppressSessionExpiredEvent?: boolean
  skipAuthRefresh?: boolean
}): Promise<AuthUser> {
  return apiJson<AuthUser>('/api/v1/auth/me', {
    method: 'GET',
    trackActivity: true,
    activityDetail: 'Verified session & loaded GitHub profile',
    suppressSessionExpiredEvent: options?.suppressSessionExpiredEvent ?? true,
    skipAuthRefresh: options?.skipAuthRefresh ?? false,
  })
}

export async function rotateRefreshToken(): Promise<boolean> {
  return performTokenRefresh({ emitOnFailure: false })
}

export async function logoutCurrentSession(): Promise<void> {
  await apiFetch('/api/v1/auth/logout', {
    method: 'POST',
    skipAuthRefresh: true,
    suppressSessionExpiredEvent: true,
    trackActivity: true,
    activityDetail: 'Revoked refresh token & cleared cookies',
  })
}

export async function logoutAllSessions(): Promise<void> {
  await apiFetch('/api/v1/auth/logout-all', {
    method: 'POST',
    skipAuthRefresh: false,
    suppressSessionExpiredEvent: true,
    trackActivity: true,
    activityDetail: 'Revoked all active sessions & cleared cookies',
  })
}
