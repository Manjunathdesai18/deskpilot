export type Role = 'ADMIN' | 'AGENT' | 'VIEWER'
export type TicketStatus = 'OPEN' | 'PENDING' | 'RESOLVED' | 'CLOSED'
export type TicketPriority = 'LOW' | 'NORMAL' | 'HIGH' | 'URGENT'
export type TicketSource = 'MANUAL' | 'EMAIL' | 'WEBHOOK' | 'API'
export type TriageStatus = 'PENDING' | 'TRIAGED' | 'NEEDS_REVIEW' | 'FAILED' | 'SKIPPED'
export type AuthorType = 'AGENT' | 'CUSTOMER' | 'AI' | 'SYSTEM'

export interface User {
  id: string
  email: string
  name: string
  role: Role
}

export interface Tenant {
  id: string
  name: string
  slug: string
  plan: string
  timezone: string
}

export interface Session {
  accessToken: string
  refreshToken: string
  expiresIn: number
  user: User
  tenant: Tenant
}

export interface Citation {
  articleId: string
  title: string
}

export interface Comment {
  id: string
  authorType: AuthorType
  authorName: string
  body: string
  internal: boolean
  citations: Citation[]
  createdAt: string
}

export interface SlaView {
  firstResponseDueAt: string | null
  resolutionDueAt: string | null
  firstRespondedAt: string | null
  resolvedAt: string | null
  firstResponseBreached: boolean
  resolutionBreached: boolean
  state: string
}

export interface AiView {
  triageStatus: TriageStatus
  confidence: number | null
  summary: string | null
  suggestedReply: string | null
  citations: Citation[]
}

export interface TicketSummary {
  id: string
  subject: string
  requesterName: string
  requesterEmail: string
  status: TicketStatus
  priority: TicketPriority
  category: string
  sentiment: string | null
  assigneeId: string | null
  tags: string[]
  source: TicketSource
  triageStatus: TriageStatus
  aiConfidence: number | null
  firstResponseBreached: boolean
  resolutionBreached: boolean
  slaState: string
  firstResponseDueAt: string | null
  resolutionDueAt: string | null
  createdAt: string
  updatedAt: string
}

export interface TicketDetail {
  ticket: TicketSummary
  description: string
  messageId: string | null
  sla: SlaView
  ai: AiView
  comments: Comment[]
  firstRespondedAt: string | null
  resolvedAt: string | null
  closedAt: string | null
}

export interface TicketPage {
  items: TicketSummary[]
  nextCursor: string | null
  total: number
}

export interface Article {
  id: string
  title: string
  body: string
  category: string
  tags: string[]
  createdAt: string
  updatedAt: string
}

export interface UserListItem extends User {
  active: boolean
  totpEnabled: boolean
  createdAt: string
}

export interface ApiKey {
  id: string
  name: string
  prefix: string
  scopes: string[]
  createdAt: string
  lastUsedAt: string | null
  revoked: boolean
}

export interface CreatedApiKey {
  id: string
  name: string
  prefix: string
  key: string
  scopes: string[]
  createdAt: string
}

export interface AuditEntry {
  id: string
  actor: string
  action: string
  entityType: string
  entityId: string
  diff: string
  createdAt: string
}

export interface AnalyticsSummary {
  activeTickets: number
  unassignedTickets: number
  breachedTickets: number
  totalTickets: number
  avgFirstResponseMinutes: number
  avgResolutionMinutes: number
  slaCompliancePct: number
  aiTriaged: number
  needsReview: number
  aiAvgConfidence: number
  volumeByDay: { date: string; count: number }[]
  volumeByCategory: { category: string; count: number }[]
  statusBreakdown: { status: string; count: number }[]
  priorityBreakdown: { priority: string; count: number }[]
}

export interface SlaPolicy {
  id: string
  name: string
  priority: TicketPriority
  firstResponseMinutes: number
  resolutionMinutes: number
  timezone: string
  workdayStart: number
  workdayEnd: number
  workdays: string
}

export interface TicketFilters {
  status?: TicketStatus | ''
  priority?: TicketPriority | ''
  triageStatus?: TriageStatus | '' | ''
  assigneeId?: string
  unassigned?: boolean
  q?: string
  cursor?: string
  limit?: number
}
