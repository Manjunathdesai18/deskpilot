import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { ChevronDown, ChevronRight, ScrollText, Search, ShieldCheck } from 'lucide-react'
import { api } from '../lib/api'
import { formatDateTime, timeAgo } from '../lib/format'
import { Avatar, EmptyState, ErrorState, LoadingBlock } from '../components/ui'

function actionTone(action: string): string {
  if (action.startsWith('sla.')) return 'bg-rose-50 text-rose-700 ring-rose-100'
  if (action.startsWith('ticket.created')) return 'bg-emerald-50 text-emerald-700 ring-emerald-100'
  if (action.startsWith('ticket.replied')) return 'bg-brand-50 text-brand-700 ring-brand-100'
  if (action.startsWith('ticket.')) return 'bg-sky-50 text-sky-700 ring-sky-100'
  if (action.startsWith('knowledge.')) return 'bg-violet-50 text-violet-700 ring-violet-100'
  if (action.startsWith('api_key.')) return 'bg-amber-50 text-amber-800 ring-amber-100'
  if (action.startsWith('tenant.')) return 'bg-slate-100 text-slate-600 ring-slate-200'
  return 'bg-slate-100 text-slate-600 ring-slate-200'
}

export default function AuditPage() {
  const [search, setSearch] = useState('')
  const [action, setAction] = useState('')
  const [expanded, setExpanded] = useState<Set<string>>(new Set())

  const query = useQuery({ queryKey: ['audit', 120], queryFn: () => api.audit(120) })
  const entries = query.data ?? []

  const actions = useMemo(() => {
    const set = new Set(entries.map((entry) => entry.action))
    return Array.from(set).sort()
  }, [entries])

  const filtered = useMemo(() => {
    const term = search.trim().toLowerCase()
    return entries.filter((entry) => {
      if (action && entry.action !== action) return false
      if (!term) return true
      return (
        entry.actor.toLowerCase().includes(term) ||
        entry.action.toLowerCase().includes(term) ||
        entry.entityId.toLowerCase().includes(term) ||
        entry.diff.toLowerCase().includes(term)
      )
    })
  }, [entries, search, action])

  function toggle(id: string) {
    setExpanded((current) => {
      const next = new Set(current)
      if (next.has(id)) next.delete(id)
      else next.add(id)
      return next
    })
  }

  function pretty(diff: string): string {
    try {
      return JSON.stringify(JSON.parse(diff), null, 2)
    } catch {
      return diff
    }
  }

  return (
    <div className="mx-auto w-full max-w-[1360px] px-4 pb-16 pt-7 sm:px-6 lg:px-8">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <div className="flex items-center gap-2">
            <span className="flex h-5 w-5 items-center justify-center rounded-md border border-line bg-white shadow-sm">
              <ScrollText className="h-3 w-3 text-slate-500" />
            </span>
            <p className="text-[9.5px] font-semibold uppercase tracking-[0.18em] text-slate-400">Accountability</p>
          </div>
          <h2 className="mt-2 text-[29px] font-semibold leading-tight tracking-[-0.03em] text-slate-900">Audit log</h2>
          <p className="mt-1.5 max-w-2xl text-[12.5px] leading-5 text-slate-500">
            Immutable, tenant-scoped evidence of every mutation: who changed what, when, and the before/after diff.
          </p>
        </div>
        <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-200/80 bg-emerald-50/80 px-2.5 py-1 text-[10px] font-medium text-emerald-700">
          <ShieldCheck className="h-3 w-3" />
          Append-only
        </span>
      </div>

      <div className="mt-5 overflow-hidden rounded-2xl border border-line bg-white shadow-card">
        <div className="border-b border-line/80 px-3 py-2.5">
          <div className="flex flex-wrap items-center gap-2">
            <div className="relative min-w-[200px] flex-1 sm:max-w-sm">
              <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
              <input
                value={search}
                onChange={(event) => setSearch(event.target.value)}
                placeholder="Search actor, entity, or diff"
                className="h-8 w-full rounded-lg border border-line bg-white pl-8 pr-3 text-[11.5px] text-slate-700 shadow-[0_1px_2px_rgba(9,9,11,0.03)] outline-none transition placeholder:text-slate-400 focus:border-brand-400 focus:ring-4 focus:ring-brand-500/10"
              />
            </div>
            <select
              value={action}
              onChange={(event) => setAction(event.target.value)}
              className="h-8 cursor-pointer rounded-lg border border-line bg-white px-2 text-[11.5px] text-slate-600 shadow-[0_1px_2px_rgba(9,9,11,0.03)] outline-none transition hover:border-slate-300 focus:border-brand-400"
            >
              <option value="">All actions</option>
              {actions.map((item) => (
                <option key={item} value={item}>
                  {item}
                </option>
              ))}
            </select>
            <span className="ml-auto flex items-center gap-1.5 text-[10px] text-slate-400">
              <ScrollText className="h-3 w-3" />
              {filtered.length} of {entries.length} entries
            </span>
          </div>
        </div>

        {query.isPending ? (
          <LoadingBlock label="Loading audit trail" />
        ) : query.isError ? (
          <div className="p-6">
            <ErrorState
              message={query.error instanceof Error ? query.error.message : 'The audit trail could not be loaded.'}
              onRetry={() => void query.refetch()}
            />
          </div>
        ) : filtered.length === 0 ? (
          <div className="p-6">
            <EmptyState title="No audit entries match" description="Try a different action or clear the search term." />
          </div>
        ) : (
          <div>
            <div className="hidden grid-cols-[24px_140px_1fr_180px_130px] gap-3 border-b border-line/70 bg-[#fafafb] px-4 py-2 text-[9px] font-semibold uppercase tracking-[0.12em] text-slate-400 md:grid">
              <span />
              <span>When</span>
              <span>Event</span>
              <span>Actor</span>
              <span>Entity</span>
            </div>
            <div className="divide-y divide-line/70">
              {filtered.map((entry) => {
                const open = expanded.has(entry.id)
                return (
                  <div key={entry.id}>
                    <button
                      type="button"
                      onClick={() => toggle(entry.id)}
                      className="grid w-full grid-cols-[20px_1fr] gap-3 px-4 py-3 text-left transition hover:bg-[#fafafb] md:grid-cols-[24px_140px_1fr_180px_130px] md:items-center"
                    >
                      <span className="text-slate-300">
                        {open ? <ChevronDown className="h-3.5 w-3.5" /> : <ChevronRight className="h-3.5 w-3.5" />}
                      </span>
                      <span className="min-w-0">
                        <span className="block text-[10.5px] font-medium text-slate-600">{timeAgo(entry.createdAt)}</span>
                        <span className="block truncate font-mono text-[9px] text-slate-400">
                          {formatDateTime(entry.createdAt)}
                        </span>
                      </span>
                      <span className="flex min-w-0 flex-wrap items-center gap-2">
                        <span className={`inline-flex rounded-md px-1.5 py-0.5 font-mono text-[9.5px] font-medium ring-1 ring-inset ${actionTone(entry.action)}`}>
                          {entry.action}
                        </span>
                        <span className="hidden truncate text-[10px] text-slate-400 lg:inline">
                          {entry.entityType}:{entry.entityId.slice(0, 8)}
                        </span>
                      </span>
                      <span className="hidden min-w-0 items-center gap-2 md:flex">
                        <Avatar name={entry.actor} size="sm" />
                        <span className="truncate text-[10.5px] text-slate-600">{entry.actor}</span>
                      </span>
                      <span className="hidden truncate font-mono text-[9px] text-slate-400 md:block">
                        {entry.entityType} · {entry.entityId.slice(0, 8)}
                      </span>
                    </button>
                    {open && (
                      <div className="border-t border-line/70 bg-[#fafafb] px-4 py-4 md:pl-[187px]">
                        <div className="grid gap-4 text-[10.5px] lg:grid-cols-[180px_1fr]">
                          <div>
                            <p className="text-[9px] font-semibold uppercase tracking-[0.12em] text-slate-400">Entity</p>
                            <p className="mt-1 break-all font-mono text-[9.5px] leading-5 text-slate-500">
                              {entry.entityType} / {entry.entityId}
                            </p>
                            <p className="mt-3 text-[9px] font-semibold uppercase tracking-[0.12em] text-slate-400">Actor</p>
                            <div className="mt-1 flex items-center gap-1.5">
                              <Avatar name={entry.actor} size="sm" />
                              <p className="truncate text-slate-500">{entry.actor}</p>
                            </div>
                            <p className="mt-3 text-[9px] font-semibold uppercase tracking-[0.12em] text-slate-400">Recorded</p>
                            <p className="mt-1 text-slate-500">{formatDateTime(entry.createdAt)}</p>
                          </div>
                          <div className="min-w-0">
                            <p className="text-[9px] font-semibold uppercase tracking-[0.12em] text-slate-400">Diff</p>
                            <pre className="mt-1 overflow-x-auto rounded-xl border border-ink-800 bg-ink-950 p-3.5 font-mono text-[10px] leading-5 text-slate-300 shadow-inner">
                              {pretty(entry.diff)}
                            </pre>
                          </div>
                        </div>
                      </div>
                    )}
                  </div>
                )
              })}
            </div>
          </div>
        )}
      </div>

      <p className="mt-4 flex items-center justify-center gap-1.5 text-[10px] text-slate-400">
        <ShieldCheck className="h-3 w-3 text-emerald-500" />
        Audit entries are append-only and scoped to this tenant. Seeded history is included.
      </p>
    </div>
  )
}
