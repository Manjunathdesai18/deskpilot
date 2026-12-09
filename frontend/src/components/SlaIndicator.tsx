import { AlarmClock, CheckCircle2, ShieldAlert } from 'lucide-react'
import { remainingLabel } from '../lib/format'
import type { TicketSummary } from '../lib/types'

export function nextSlaDue(ticket: Pick<TicketSummary, 'firstResponseDueAt' | 'resolutionDueAt'>): string | null {
  const candidates = [ticket.firstResponseDueAt, ticket.resolutionDueAt].filter(
    (value): value is string => Boolean(value),
  )
  if (candidates.length === 0) return null
  return candidates.sort((left, right) => new Date(left).getTime() - new Date(right).getTime())[0]
}

export function SlaIndicator({ ticket, compact = false }: { ticket: TicketSummary; compact?: boolean }) {
  if (ticket.slaState === 'MET') {
    return (
      <span className="inline-flex items-center gap-1.5 text-[11px] font-medium text-slate-400">
        <CheckCircle2 className="h-3.5 w-3.5 text-emerald-500" />
        SLA met
      </span>
    )
  }
  if (ticket.slaState === 'BREACHED') {
    return (
      <span className="inline-flex items-center gap-1.5 rounded-full bg-rose-50 px-1.5 py-0.5 text-[10px] font-semibold text-rose-600 ring-1 ring-inset ring-rose-100">
        <ShieldAlert className="h-3 w-3" />
        SLA breached
      </span>
    )
  }
  const due = nextSlaDue(ticket)
  const remaining = remainingLabel(due)
  const atRisk = ticket.slaState === 'AT_RISK'
  return (
    <span
      className={`inline-flex items-center gap-1.5 text-[11px] font-medium ${atRisk ? 'text-amber-600' : 'text-slate-500'}`}
      title={due ? `Next SLA due ${new Date(due).toLocaleString()}` : undefined}
    >
      <AlarmClock className={`h-3.5 w-3.5 ${atRisk ? 'text-amber-500' : 'text-slate-400'}`} />
      {remainingLabel(due).label}
      {!compact && <span className="text-slate-400">{remaining.overdue ? 'overdue' : 'left'}</span>}
    </span>
  )
}
