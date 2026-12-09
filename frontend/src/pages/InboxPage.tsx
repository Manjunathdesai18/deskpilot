import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { keepPreviousData, useInfiniteQuery, useQuery } from '@tanstack/react-query'
import {
  CheckCircle2,
  ChevronRight,
  Filter,
  Inbox as InboxIcon,
  Loader2,
  Plus,
  Search,
  Sparkles,
  UserRoundX,
  X,
} from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { timeAgo } from '../lib/format'
import type { AnalyticsSummary, TicketPriority, TicketStatus, TriageStatus } from '../lib/types'
import {
  Avatar,
  EmptyState,
  ErrorState,
  Kbd,
  PriorityBadge,
  Skeleton,
  StatusBadge,
  TriageBadge,
  buttonSecondary,
} from '../components/ui'
import { SlaIndicator } from '../components/SlaIndicator'
import { NewTicketDialog } from '../components/NewTicketDialog'

const STATUS_TABS: { value: TicketStatus | ''; label: string }[] = [
  { value: '', label: 'All' },
  { value: 'OPEN', label: 'Open' },
  { value: 'PENDING', label: 'Pending' },
  { value: 'RESOLVED', label: 'Resolved' },
  { value: 'CLOSED', label: 'Closed' },
]

function greeting(): string {
  const hour = new Date().getHours()
  if (hour < 12) return 'Good morning'
  if (hour < 18) return 'Good afternoon'
  return 'Good evening'
}

export default function InboxPage() {
  const { user, tenant } = useAuth()
  const [params, setParams] = useSearchParams()
  const searchRef = useRef<HTMLInputElement>(null)
  const [composeOpen, setComposeOpen] = useState(false)

  const status = (params.get('status') ?? '') as TicketStatus | ''
  const priority = (params.get('priority') ?? '') as TicketPriority | ''
  const triageStatus = (params.get('triage') ?? '') as TriageStatus | ''
  const unassigned = params.get('unassigned') === 'true'
  const queryParam = params.get('q') ?? ''
  const [search, setSearch] = useState(queryParam)

  useEffect(() => {
    setSearch(queryParam)
  }, [queryParam])

  useEffect(() => {
    const timer = window.setTimeout(() => {
      const next = new URLSearchParams(params)
      if (search.trim()) next.set('q', search.trim())
      else next.delete('q')
      next.delete('cursor')
      if (next.toString() !== params.toString()) {
        setParams(next, { replace: true })
      }
    }, 320)
    return () => window.clearTimeout(timer)
    // Only the typed value should drive the debounce; params/setParams are stable enough here.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [search])

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      const target = event.target as HTMLElement | null
      const typing = target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName)
      if (event.key === '/' && !typing) {
        event.preventDefault()
        searchRef.current?.focus()
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [])

  const filters = { status, priority, triageStatus, unassigned, q: queryParam, limit: 30 }
  const ticketsQuery = useInfiniteQuery({
    queryKey: ['tickets', 'inbox', filters],
    queryFn: ({ pageParam }) => api.listTickets({ ...filters, cursor: pageParam || undefined }),
    initialPageParam: '',
    getNextPageParam: (last) => last.nextCursor || undefined,
    placeholderData: keepPreviousData,
  })

  const analyticsQuery = useQuery({
    queryKey: ['analytics', 'inbox'],
    queryFn: () => api.analytics(14),
    refetchInterval: 60_000,
  })

  const usersQuery = useQuery({ queryKey: ['users'], queryFn: api.listUsers })
  const users = useMemo(() => new Map((usersQuery.data ?? []).map((member) => [member.id, member])), [usersQuery.data])

  const tickets = ticketsQuery.data?.pages.flatMap((page) => page.items) ?? []
  const total = ticketsQuery.data?.pages[0]?.total ?? 0
  const activeFilters = Boolean(status || priority || triageStatus || unassigned || queryParam)

  function setFilter(key: string, value: string) {
    const next = new URLSearchParams(params)
    if (value) next.set(key, value)
    else next.delete(key)
    next.delete('cursor')
    setParams(next)
  }

  function clearFilters() {
    setSearch('')
    setParams(new URLSearchParams())
  }

  const stats = analyticsQuery.data

  return (
    <div className="mx-auto w-full max-w-[1360px] px-4 pb-14 pt-7 sm:px-6 lg:px-8">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <div className="flex items-center gap-2">
            <span className="flex h-5 w-5 items-center justify-center rounded-md border border-line bg-white shadow-sm">
              <InboxIcon className="h-3 w-3 text-slate-500" />
            </span>
            <p className="text-[9.5px] font-semibold uppercase tracking-[0.18em] text-slate-400">Shared inbox</p>
          </div>
          <h2 className="mt-2 text-[29px] font-semibold leading-tight tracking-[-0.03em] text-slate-900">
            {greeting()}, {user?.name.split(' ')[0]}
          </h2>
          <p className="mt-1.5 text-[12.5px] text-slate-500">
            {total > 0 ? `${total} conversations match this view.` : 'Every conversation, triaged and prioritised.'}
          </p>
        </div>
        <div className="flex items-center gap-2">
          <button
            type="button"
            className={`inline-flex items-center gap-2 rounded-lg border px-3 py-2 text-[12px] font-medium shadow-[0_1px_2px_rgba(9,9,11,0.03)] transition ${
              triageStatus === 'NEEDS_REVIEW'
                ? 'border-violet-200 bg-violet-50 text-violet-700'
                : 'border-line bg-white text-slate-600 hover:border-slate-300 hover:bg-slate-50'
            }`}
            onClick={() => setFilter('triage', triageStatus === 'NEEDS_REVIEW' ? '' : 'NEEDS_REVIEW')}
          >
            <Sparkles className={`h-3.5 w-3.5 ${triageStatus === 'NEEDS_REVIEW' ? 'text-violet-500' : 'text-slate-400'}`} />
            {triageStatus === 'NEEDS_REVIEW' ? 'Review queue on' : 'Review queue'}
          </button>
        </div>
      </div>

      <section className="mt-6 overflow-hidden rounded-2xl border border-line bg-white shadow-card">
        <div className="grid grid-cols-2 lg:grid-cols-[repeat(4,minmax(0,1fr))_230px]">
          <Metric
            label="Active tickets"
            value={stats ? String(stats.activeTickets) : '—'}
            hint="Open or pending"
            dot="bg-brand-500"
          />
          <Metric
            label="Unassigned"
            value={stats ? String(stats.unassignedTickets) : '—'}
            hint={unassigned ? 'Filter applied' : 'Needs an owner'}
            dot="bg-amber-500"
            onClick={() => setFilter('unassigned', unassigned ? '' : 'true')}
            active={unassigned}
          />
          <Metric
            label="SLA breached"
            value={stats ? String(stats.breachedTickets) : '—'}
            hint="On active tickets"
            dot="bg-rose-500"
          />
          <Metric
            label="AI triaged"
            value={stats ? String(stats.aiTriaged) : '—'}
            hint={stats ? `${Math.round(stats.aiAvgConfidence * 100)}% avg confidence` : 'Grounded in KB'}
            dot="bg-violet-500"
            onClick={() => setFilter('triage', triageStatus === 'NEEDS_REVIEW' ? '' : 'NEEDS_REVIEW')}
            active={triageStatus === 'NEEDS_REVIEW'}
          />
          <div className="relative hidden flex-col justify-between overflow-hidden border-l border-line bg-[#fbfbfd] p-4 lg:flex">
            <div className="flex items-center justify-between">
              <p className="text-[9.5px] font-semibold uppercase tracking-[0.14em] text-slate-400">14-day volume</p>
              <span className="flex items-center gap-1 text-[9.5px] text-emerald-600">
                <span className="h-1 w-1 rounded-full bg-emerald-500" />
                live
              </span>
            </div>
            <VolumeSparkline data={stats?.volumeByDay ?? []} />
          </div>
        </div>
      </section>

      <div className="mt-4 overflow-hidden rounded-2xl border border-line bg-white shadow-card">
        <div className="border-b border-line/80 px-3 py-2.5 sm:px-3.5">
          <div className="flex flex-wrap items-center gap-2">
            <div className="no-scrollbar flex max-w-full items-center gap-0.5 overflow-x-auto rounded-lg bg-[#f4f4f7] p-0.5">
              {STATUS_TABS.map((tab) => (
                <button
                  key={tab.label}
                  type="button"
                  onClick={() => setFilter('status', tab.value)}
                  className={`shrink-0 rounded-md px-2.5 py-1.5 text-[11.5px] font-medium transition ${
                    status === tab.value
                      ? 'bg-white text-slate-900 shadow-[0_1px_2px_rgba(9,9,11,0.08)]'
                      : 'text-slate-500 hover:text-slate-800'
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>

            <div className="relative w-full sm:w-auto sm:min-w-[180px] sm:flex-1">
              <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
              <input
                ref={searchRef}
                value={search}
                onChange={(event) => setSearch(event.target.value)}
                placeholder="Search subject, requester, or tag"
                className="h-8 w-full rounded-lg border border-line bg-white pl-8 pr-8 text-[11.5px] text-slate-700 shadow-[0_1px_2px_rgba(9,9,11,0.03)] outline-none transition placeholder:text-slate-400 focus:border-brand-400 focus:ring-4 focus:ring-brand-500/10"
              />
              {search ? (
                <button
                  type="button"
                  onClick={() => setSearch('')}
                  className="absolute right-2 top-1/2 -translate-y-1/2 rounded p-0.5 text-slate-400 transition hover:bg-slate-100 hover:text-slate-600"
                  aria-label="Clear search"
                >
                  <X className="h-3 w-3" />
                </button>
              ) : (
                <span className="pointer-events-none absolute right-2 top-1/2 hidden -translate-y-1/2 sm:block">
                  <Kbd>/</Kbd>
                </span>
              )}
            </div>

            <select
              value={priority}
              onChange={(event) => setFilter('priority', event.target.value)}
              className="h-8 cursor-pointer rounded-lg border border-line bg-white px-2 text-[11.5px] text-slate-600 shadow-[0_1px_2px_rgba(9,9,11,0.03)] outline-none transition hover:border-slate-300 focus:border-brand-400"
              aria-label="Filter by priority"
            >
              <option value="">All priorities</option>
              <option value="URGENT">Urgent</option>
              <option value="HIGH">High</option>
              <option value="NORMAL">Normal</option>
              <option value="LOW">Low</option>
            </select>

            <select
              value={triageStatus}
              onChange={(event) => setFilter('triage', event.target.value)}
              className="h-8 cursor-pointer rounded-lg border border-line bg-white px-2 text-[11.5px] text-slate-600 shadow-[0_1px_2px_rgba(9,9,11,0.03)] outline-none transition hover:border-slate-300 focus:border-brand-400"
              aria-label="Filter by AI triage state"
            >
              <option value="">All AI states</option>
              <option value="TRIAGED">Triaged</option>
              <option value="NEEDS_REVIEW">Needs review</option>
              <option value="PENDING">Pending</option>
              <option value="FAILED">Failed</option>
            </select>

            <button
              type="button"
              onClick={() => setFilter('unassigned', unassigned ? '' : 'true')}
              className={`inline-flex h-8 items-center gap-1.5 rounded-lg border px-2.5 text-[11.5px] font-medium transition ${
                unassigned
                  ? 'border-brand-200 bg-brand-50 text-brand-700'
                  : 'border-line bg-white text-slate-500 hover:border-slate-300 hover:bg-slate-50'
              }`}
            >
              <Filter className="h-3 w-3" />
              Unassigned
            </button>

            {activeFilters && (
              <button
                type="button"
                onClick={clearFilters}
                className="text-[11px] font-medium text-slate-400 underline-offset-2 transition hover:text-slate-700 hover:underline"
              >
                Reset
              </button>
            )}
          </div>
        </div>

        {ticketsQuery.isPending ? (
          <TicketListSkeleton />
        ) : ticketsQuery.isError ? (
          <div className="p-6">
            <ErrorState
              message={ticketsQuery.error instanceof Error ? ticketsQuery.error.message : 'The inbox could not be loaded.'}
              onRetry={() => void ticketsQuery.refetch()}
            />
          </div>
        ) : tickets.length === 0 ? (
          <div className="p-6">
            <EmptyState
              title={activeFilters ? 'No tickets match this view' : 'The inbox is clear'}
              description={
                activeFilters
                  ? 'Try widening the status, priority, or AI triage filters.'
                  : 'New email and manual tickets will appear here the moment they arrive.'
              }
              action={
                activeFilters ? (
                  <button type="button" className={buttonSecondary} onClick={clearFilters}>
                    Clear filters
                  </button>
                ) : (
                  <button type="button" className={buttonSecondary} onClick={() => setComposeOpen(true)}>
                    <Plus className="h-3.5 w-3.5" />
                    Create a ticket
                  </button>
                )
              }
            />
          </div>
        ) : (
          <div>
            <div className="flex items-center justify-between border-b border-line/70 bg-[#fafafb] px-4 py-2">
              <span className="text-[9.5px] font-semibold uppercase tracking-[0.14em] text-slate-400">
                Conversations
              </span>
              <span className="flex items-center gap-3 text-[10px] text-slate-400">
                <span>{tickets.length} shown</span>
                <span className="hidden items-center gap-1 sm:flex">
                  Newest activity
                  <ChevronRight className="h-2.5 w-2.5 rotate-90" />
                </span>
              </span>
            </div>
            <div className="divide-y divide-line/70">
              {tickets.map((ticket) => {
                const assignee = ticket.assigneeId ? users.get(ticket.assigneeId) : undefined
                return (
                  <Link
                    key={ticket.id}
                    to={`/tickets/${ticket.id}`}
                    className="group relative block px-4 py-3.5 transition hover:bg-[#fafafb] focus-visible:bg-[#fafafb]"
                  >
                    {(ticket.priority === 'URGENT' || ticket.priority === 'HIGH') && (
                      <span
                        className={`absolute inset-y-4 left-0 w-[2px] rounded-r-full ${
                          ticket.priority === 'URGENT' ? 'bg-rose-500' : 'bg-amber-400'
                        }`}
                      />
                    )}
                    <div className="flex gap-3">
                      <Avatar name={ticket.requesterName} />
                      <div className="min-w-0 flex-1">
                        <div className="flex items-start justify-between gap-3">
                          <div className="min-w-0">
                            <p className="truncate text-[13px] font-semibold tracking-[-0.005em] text-slate-900 transition group-hover:text-brand-700">
                              {ticket.subject}
                            </p>
                            <p className="mt-0.5 truncate text-[11px] text-slate-500">
                              {ticket.requesterName}
                              <span className="mx-1.5 text-slate-300">·</span>
                              <span className="text-slate-400">{ticket.requesterEmail}</span>
                            </p>
                          </div>
                          <div className="flex shrink-0 flex-col items-end gap-1">
                            <span className="text-[10px] tabular-nums text-slate-400">{timeAgo(ticket.updatedAt)}</span>
                            <ChevronRight className="h-3 w-3 text-slate-300 opacity-0 transition group-hover:translate-x-0.5 group-hover:opacity-100" />
                          </div>
                        </div>

                        <div className="mt-2 flex flex-wrap items-center gap-x-2 gap-y-1.5">
                          <StatusBadge status={ticket.status} />
                          <PriorityBadge priority={ticket.priority} />
                          <TriageBadge status={ticket.triageStatus} confidence={ticket.aiConfidence} />
                          <SlaIndicator ticket={ticket} compact />
                          {ticket.tags.slice(0, 2).map((tag) => (
                            <span
                              key={tag}
                              className="hidden rounded border border-line bg-white px-1.5 py-0.5 text-[9.5px] text-slate-400 sm:inline"
                            >
                              {tag}
                            </span>
                          ))}
                          <span className="ml-auto hidden items-center gap-1.5 sm:flex">
                            {assignee ? (
                              <>
                                <Avatar name={assignee.name} size="sm" />
                                <span className="text-[10px] text-slate-400">{assignee.name.split(' ')[0]}</span>
                              </>
                            ) : (
                              <>
                                <span className="flex h-7 w-7 items-center justify-center rounded-full border border-dashed border-slate-300 text-slate-400">
                                  <UserRoundX className="h-3 w-3" />
                                </span>
                                <span className="text-[10px] text-slate-400">Unassigned</span>
                              </>
                            )}
                          </span>
                        </div>
                      </div>
                    </div>
                  </Link>
                )
              })}
            </div>

            {ticketsQuery.hasNextPage && (
              <div className="border-t border-line/70 bg-[#fafafb] p-3 text-center">
                <button
                  type="button"
                  className={buttonSecondary}
                  onClick={() => void ticketsQuery.fetchNextPage()}
                  disabled={ticketsQuery.isFetchingNextPage}
                >
                  {ticketsQuery.isFetchingNextPage ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : null}
                  Load more conversations
                </button>
              </div>
            )}
          </div>
        )}
      </div>

      <div className="mt-4 flex flex-wrap items-center justify-between gap-2 px-1 text-[10px] text-slate-400">
        <span className="inline-flex items-center gap-1.5">
          <CheckCircle2 className="h-3 w-3 text-emerald-500" />
          Real-time updates streamed over SSE
        </span>
        <span className="inline-flex items-center gap-1.5">
          <span className="h-1 w-1 rounded-full bg-slate-300" />
          SLA timers respect business hours · {tenant?.timezone ?? 'tenant timezone'}
        </span>
      </div>

      <NewTicketDialog open={composeOpen} onClose={() => setComposeOpen(false)} />
    </div>
  )
}

function Metric({
  label,
  value,
  hint,
  dot,
  onClick,
  active,
}: {
  label: string
  value: string
  hint: string
  dot: string
  onClick?: () => void
  active?: boolean
}) {
  const content = (
    <>
      <div className="flex items-center gap-1.5">
        <span className={`h-1.5 w-1.5 rounded-full ${dot}`} />
        <span className="text-[9.5px] font-semibold uppercase tracking-[0.12em] text-slate-400">{label}</span>
      </div>
      <p className="mt-2 text-[25px] font-semibold leading-7 tracking-[-0.03em] tabular-nums text-slate-900">{value}</p>
      <p className="mt-0.5 truncate text-[10px] text-slate-400">{hint}</p>
    </>
  )

  const base =
    'relative border-b border-line p-4 text-left transition sm:border-r lg:border-b-0 [&:nth-child(2)]:border-r-0 lg:[&:nth-child(2)]:border-r'
  if (!onClick) {
    return <div className={base}>{content}</div>
  }
  return (
    <button
      type="button"
      onClick={onClick}
      className={`${base} hover:bg-[#fafafb] ${active ? 'bg-brand-50/40' : ''}`}
    >
      {content}
    </button>
  )
}

function VolumeSparkline({ data }: { data: AnalyticsSummary['volumeByDay'] }) {
  if (data.length === 0) {
    return <div className="mt-2 h-12 rounded-md skeleton" />
  }
  const width = 190
  const height = 52
  const max = Math.max(1, ...data.map((point) => point.count))
  const step = data.length > 1 ? width / (data.length - 1) : width
  const points = data.map((point, index) => ({
    x: index * step,
    y: height - 5 - (point.count / max) * (height - 12),
  }))
  const line = points.map((point, index) => `${index === 0 ? 'M' : 'L'}${point.x.toFixed(1)},${point.y.toFixed(1)}`).join(' ')
  const area = `${line} L${width},${height} L0,${height} Z`
  const total = data.reduce((sum, point) => sum + point.count, 0)
  const last = points[points.length - 1]

  return (
    <div className="mt-2">
      <svg viewBox={`0 0 ${width} ${height}`} className="h-[52px] w-full" preserveAspectRatio="none" aria-hidden="true">
        <defs>
          <linearGradient id="inbox-spark" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="#6366f1" stopOpacity="0.22" />
            <stop offset="100%" stopColor="#6366f1" stopOpacity="0" />
          </linearGradient>
        </defs>
        <path d={area} fill="url(#inbox-spark)" />
        <path d={line} fill="none" stroke="#6366f1" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" />
        <circle cx={last.x} cy={last.y} r="2.2" fill="#6366f1" />
      </svg>
      <div className="mt-1 flex items-center justify-between text-[9.5px] text-slate-400">
        <span>{total} created</span>
        <span>last 14 days</span>
      </div>
    </div>
  )
}

function TicketListSkeleton() {
  return (
    <div className="divide-y divide-line/70">
      {Array.from({ length: 6 }).map((_, index) => (
        <div key={index} className="flex gap-3 px-4 py-4">
          <Skeleton className="h-9 w-9 rounded-full" />
          <div className="flex-1">
            <div className="flex items-center justify-between gap-6">
              <Skeleton className="h-3.5 w-[45%]" />
              <Skeleton className="h-2.5 w-12" />
            </div>
            <Skeleton className="mt-2 h-2.5 w-[28%]" />
            <div className="mt-3 flex gap-2">
              <Skeleton className="h-4 w-14 rounded-full" />
              <Skeleton className="h-4 w-16 rounded-full" />
              <Skeleton className="h-4 w-20 rounded-full" />
            </div>
          </div>
        </div>
      ))}
    </div>
  )
}
