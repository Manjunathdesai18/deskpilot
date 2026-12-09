import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  useSyncExternalStore,
  type ReactNode,
} from 'react'
import { api } from './api'
import { getSession, setSession, subscribeSession } from './session'
import type { Session } from './types'

interface AuthValue {
  session: Session | null
  user: Session['user'] | null
  tenant: Session['tenant'] | null
  restoring: boolean
  login: (email: string, password: string, totpCode?: string) => Promise<void>
  logout: () => Promise<void>
  reloadIdentity: () => Promise<void>
}

const AuthContext = createContext<AuthValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const session = useSyncExternalStore(subscribeSession, getSession, getSession)
  const [restoring, setRestoring] = useState(Boolean(session))

  const reloadIdentity = useCallback(async () => {
    const identity = await api.me()
    const existing = getSession()
    if (existing) {
      setSession({ ...existing, user: identity.user, tenant: identity.tenant })
    }
  }, [])

  useEffect(() => {
    let cancelled = false
    if (!getSession()) {
      setRestoring(false)
      return
    }
    setRestoring(true)
    api
      .me()
      .then((identity) => {
        if (cancelled) return
        const existing = getSession()
        if (existing) {
          setSession({ ...existing, user: identity.user, tenant: identity.tenant })
        }
      })
      .catch(() => {
        if (!cancelled) setSession(null)
      })
      .finally(() => {
        if (!cancelled) setRestoring(false)
      })
    return () => {
      cancelled = true
    }
    // Identity is refreshed once per mounted session; token changes are handled by the API client.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const login = useCallback(async (email: string, password: string, totpCode?: string) => {
    const next = await api.login(email, password, totpCode)
    setSession(next)
    setRestoring(false)
  }, [])

  const logout = useCallback(async () => {
    const current = getSession()
    setSession(null)
    if (current) {
      try {
        await api.logout(current.refreshToken)
      } catch {
        // Logging out locally is what matters; a revoked refresh token can expire on its own.
      }
    }
  }, [])

  const value = useMemo<AuthValue>(
    () => ({
      session,
      user: session?.user ?? null,
      tenant: session?.tenant ?? null,
      restoring,
      login,
      logout,
      reloadIdentity,
    }),
    [session, restoring, login, logout, reloadIdentity],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthValue {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used inside AuthProvider')
  return context
}
