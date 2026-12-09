import { accessToken, getSession, setSession } from './session'
import type {
  AnalyticsSummary,
  ApiKey,
  Article,
  AuditEntry,
  CreatedApiKey,
  Role,
  Session,
  SlaPolicy,
  TicketDetail,
  TicketFilters,
  TicketPage,
  UserListItem,
} from './types'

export const API_BASE = (import.meta.env.VITE_API_URL as string | undefined)?.replace(/\/$/, '') ?? ''

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly details: Record<string, string>

  constructor(message: string, status = 0, code = 'network_error', details: Record<string, string> = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.details = details
  }
}

interface ErrorBody {
  message?: string
  error?: string
  details?: Record<string, string>
}

let refreshPromise: Promise<Session> | null = null

async function refreshSession(): Promise<Session> {
  const session = getSession()
  if (!session) {
    throw new ApiError('Your session has expired. Please sign in again.', 401, 'unauthorized')
  }
  if (!refreshPromise) {
    refreshPromise = (async () => {
      const response = await fetch(`${API_BASE}/api/v1/auth/refresh`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken: session.refreshToken }),
      })
      if (!response.ok) {
        setSession(null)
        throw new ApiError('Your session has expired. Please sign in again.', 401, 'unauthorized')
      }
      const next = (await response.json()) as Session
      setSession(next)
      return next
    })().finally(() => {
      refreshPromise = null
    })
  }
  return refreshPromise
}

async function request<T>(path: string, init: RequestInit = {}, retry = true): Promise<T> {
  const headers = new Headers(init.headers)
  if (init.body !== undefined && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }
  const token = accessToken()
  if (token) {
    headers.set('Authorization', `Bearer ${token}`)
  }
  let response: Response
  try {
    response = await fetch(`${API_BASE}${path}`, { ...init, headers })
  } catch (error) {
    throw new ApiError(
      error instanceof Error && error.message ? `Cannot reach the API: ${error.message}` : 'Cannot reach the API.',
      0,
      'network_error',
    )
  }

  if (response.status === 401 && retry && !path.startsWith('/api/v1/auth/')) {
    await refreshSession()
    return request<T>(path, init, false)
  }
  if (response.status === 401) {
    setSession(null)
  }

  if (response.status === 204) {
    return undefined as T
  }

  const text = await response.text()
  let body: unknown = null
  if (text) {
    try {
      body = JSON.parse(text)
    } catch {
      body = text
    }
  }

  if (!response.ok) {
    const errorBody = (typeof body === 'object' && body !== null ? body : {}) as ErrorBody
    throw new ApiError(
      errorBody.message ?? `Request failed with status ${response.status}`,
      response.status,
      errorBody.error ?? 'request_failed',
      errorBody.details ?? {},
    )
  }
  return body as T
}

function query(params: Record<string, string | number | boolean | undefined | null>): string {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      search.set(key, String(value))
    }
  })
  const serialized = search.toString()
  return serialized ? `?${serialized}` : ''
}

export const api = {
  login(email: string, password: string, totpCode?: string): Promise<Session> {
    return request<Session>('/api/v1/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password, totpCode: totpCode || undefined }),
    })
  },

  me(): Promise<{ user: Session['user']; tenant: Session['tenant'] }> {
    return request('/api/v1/auth/me')
  },

  logout(refreshToken: string): Promise<void> {
    return request('/api/v1/auth/logout', {
      method: 'POST',
      body: JSON.stringify({ refreshToken }),
    })
  },

  listTickets(filters: TicketFilters): Promise<TicketPage> {
    return request(
      `/api/v1/tickets${query({
        status: filters.status || undefined,
        priority: filters.priority || undefined,
        triageStatus: filters.triageStatus || undefined,
        assigneeId: filters.assigneeId,
        unassigned: filters.unassigned || undefined,
        q: filters.q,
        cursor: filters.cursor,
        limit: filters.limit,
      })}`,
    )
  },

  getTicket(id: string): Promise<TicketDetail> {
    return request(`/api/v1/tickets/${id}`)
  },

  createTicket(input: {
    subject: string
    description: string
    requesterEmail: string
    requesterName: string
    priority?: string
    tags?: string[]
  }): Promise<TicketDetail> {
    return request('/api/v1/tickets', { method: 'POST', body: JSON.stringify(input) })
  },

  updateTicket(
    id: string,
    input: {
      status?: string
      priority?: string
      assigneeId?: string | null
      unassign?: boolean
      tags?: string[]
      category?: string
    },
  ): Promise<TicketDetail> {
    return request(`/api/v1/tickets/${id}`, { method: 'PATCH', body: JSON.stringify(input) })
  },

  reply(id: string, body: string, internal: boolean) {
    return request(`/api/v1/tickets/${id}/reply`, {
      method: 'POST',
      body: JSON.stringify({ body, internal }),
    })
  },

  retriage(id: string): Promise<TicketDetail> {
    return request(`/api/v1/tickets/${id}/triage`, { method: 'POST' })
  },

  async listKnowledge(): Promise<Article[]> {
    return request('/api/v1/knowledge')
  },

  createArticle(input: { title: string; body: string; category: string; tags: string[] }): Promise<Article> {
    return request('/api/v1/knowledge', { method: 'POST', body: JSON.stringify(input) })
  },

  updateArticle(
    id: string,
    input: { title: string; body: string; category: string; tags: string[] },
  ): Promise<Article> {
    return request(`/api/v1/knowledge/${id}`, { method: 'PATCH', body: JSON.stringify(input) })
  },

  deleteArticle(id: string): Promise<void> {
    return request(`/api/v1/knowledge/${id}`, { method: 'DELETE' })
  },

  analytics(days: number): Promise<AnalyticsSummary> {
    return request(`/api/v1/analytics/summary${query({ days })}`)
  },

  audit(limit = 80): Promise<AuditEntry[]> {
    return request(`/api/v1/audit${query({ limit })}`)
  },

  listUsers(): Promise<UserListItem[]> {
    return request('/api/v1/users')
  },

  inviteUser(input: { email: string; name: string; role: Role; temporaryPassword: string }): Promise<UserListItem> {
    return request('/api/v1/users', { method: 'POST', body: JSON.stringify(input) })
  },

  updateUser(id: string, input: { role?: Role; active?: boolean }): Promise<UserListItem> {
    return request(`/api/v1/users/${id}`, { method: 'PATCH', body: JSON.stringify(input) })
  },

  listApiKeys(): Promise<ApiKey[]> {
    return request('/api/v1/api-keys')
  },

  createApiKey(name: string, scopes: string[]): Promise<CreatedApiKey> {
    return request('/api/v1/api-keys', { method: 'POST', body: JSON.stringify({ name, scopes }) })
  },

  revokeApiKey(id: string): Promise<void> {
    return request(`/api/v1/api-keys/${id}`, { method: 'DELETE' })
  },

  listSlaPolicies(): Promise<SlaPolicy[]> {
    return request('/api/v1/sla/policies')
  },

  getTenant(): Promise<Session['tenant']> {
    return request('/api/v1/tenant')
  },

  updateTenant(input: { name: string; timezone: string }): Promise<Session['tenant']> {
    return request('/api/v1/tenant', { method: 'PATCH', body: JSON.stringify(input) })
  },

  setupTotp(): Promise<{ secret: string; otpauthUrl: string }> {
    return request('/api/v1/auth/totp/setup', { method: 'POST' })
  },

  enableTotp(code: string): Promise<{ enabled: boolean }> {
    return request('/api/v1/auth/totp/enable', { method: 'POST', body: JSON.stringify({ code }) })
  },

  disableTotp(code: string): Promise<{ enabled: boolean }> {
    return request('/api/v1/auth/totp/disable', { method: 'POST', body: JSON.stringify({ code }) })
  },

  presence(): Promise<{ online: number }> {
    return request('/api/v1/tickets/presence')
  },

  inboundEmail(input: {
    from: string
    fromName?: string
    subject: string
    body: string
    messageId?: string
  }): Promise<{ ticketId: string; duplicate: boolean }> {
    return request('/api/v1/dev/inbound-email', { method: 'POST', body: JSON.stringify(input) })
  },
}
