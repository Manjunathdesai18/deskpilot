import type { Session } from './types'

const STORAGE_KEY = 'deskpilot.session.v1'

function read(): Session | null {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as Session
    if (!parsed.accessToken || !parsed.refreshToken || !parsed.user) return null
    return parsed
  } catch {
    return null
  }
}

let current: Session | null = read()
const listeners = new Set<() => void>()

export function getSession(): Session | null {
  return current
}

export function setSession(next: Session | null): void {
  current = next
  try {
    if (next) {
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify(next))
    } else {
      window.localStorage.removeItem(STORAGE_KEY)
    }
  } catch {
    // Storage can be unavailable in private modes; the in-memory session still works.
  }
  listeners.forEach((listener) => listener())
}

export function subscribeSession(listener: () => void): () => void {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export function accessToken(): string | null {
  return current?.accessToken ?? null
}
