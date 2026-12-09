import { useEffect, type ReactNode } from 'react'
import { AlertCircle, Inbox, Loader2, X } from 'lucide-react'
import { avatarColor, humanize, initials } from '../lib/format'
import type { TicketPriority, TicketStatus, TriageStatus } from '../lib/types'

const PRIORITY_STYLES: Record<TicketPriority, string> = {
  URGENT: 'bg-rose-50 text-rose-700 ring-rose-200/80',
  HIGH: 'bg-amber-50 text-amber-800 ring-amber-200/80',
  NORMAL: 'bg-sky-50 text-sky-700 ring-sky-200/80',
  LOW: 'bg-slate-50 text-slate-600 ring-slate-200/80',
}

const PRIORITY_DOTS: Record<TicketPriority, string> = {
  URGENT: 'bg-rose-500',
  HIGH: 'bg-amber-500',
  NORMAL: 'bg-sky-500',
  LOW: 'bg-slate-400',
}

const STATUS_STYLES: Record<TicketStatus, string> = {
  OPEN: 'bg-emerald-50 text-emerald-700 ring-emerald-200/80',
  PENDING: 'bg-amber-50 text-amber-800 ring-amber-200/80',
  RESOLVED: 'bg-sky-50 text-sky-700 ring-sky-200/80',
  CLOSED: 'bg-slate-50 text-slate-600 ring-slate-200/80',
}

const STATUS_DOTS: Record<TicketStatus, string> = {
  OPEN: 'bg-emerald-500',
  PENDING: 'bg-amber-500',
  RESOLVED: 'bg-sky-500',
  CLOSED: 'bg-slate-400',
}

const TRIAGE_STYLES: Record<TriageStatus, string> = {
  TRIAGED: 'bg-violet-50 text-violet-700 ring-violet-200/80',
  NEEDS_REVIEW: 'bg-amber-50 text-amber-800 ring-amber-200/80',
  PENDING: 'bg-slate-50 text-slate-600 ring-slate-200/80',
  FAILED: 'bg-rose-50 text-rose-700 ring-rose-200/80',
  SKIPPED: 'bg-slate-50 text-slate-500 ring-slate-200/80',
}

export function PriorityBadge({ priority, className = '' }: { priority: TicketPriority; className?: string }) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2 py-[3px] text-[10.5px] font-semibold uppercase tracking-[0.04em] ring-1 ring-inset ${PRIORITY_STYLES[priority]} ${className}`}
    >
      <span className={`h-1.5 w-1.5 rounded-full ${PRIORITY_DOTS[priority]}`} />
      {humanize(priority)}
    </span>
  )
}

export function StatusBadge({ status, className = '' }: { status: TicketStatus; className?: string }) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2 py-[3px] text-[10.5px] font-semibold ring-1 ring-inset ${STATUS_STYLES[status]} ${className}`}
    >
      <span className={`h-1.5 w-1.5 rounded-full ${STATUS_DOTS[status]}`} />
      {humanize(status)}
    </span>
  )
}

export function TriageBadge({ status, confidence }: { status: TriageStatus; confidence?: number | null }) {
  const label =
    status === 'TRIAGED' && confidence != null
      ? `AI ${Math.round(confidence * 100)}%`
      : status === 'NEEDS_REVIEW'
        ? 'Review'
        : status === 'PENDING'
          ? 'Triaging'
          : status === 'FAILED'
            ? 'Triage failed'
            : humanize(status)
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2 py-[3px] text-[10.5px] font-medium ring-1 ring-inset ${TRIAGE_STYLES[status]}`}
      title={`AI triage: ${humanize(status)}`}
    >
      {status === 'PENDING' ? (
        <Loader2 className="h-3 w-3 animate-spin" />
      ) : (
        <span className="h-1.5 w-1.5 rounded-full bg-current opacity-60" />
      )}
      {label}
    </span>
  )
}

export function Avatar({ name, size = 'md' }: { name: string; size?: 'sm' | 'md' | 'lg' }) {
  const sizes = {
    sm: 'h-7 w-7 text-[10px]',
    md: 'h-9 w-9 text-[11px]',
    lg: 'h-11 w-11 text-[13px]',
  }
  return (
    <span
      className={`inline-flex shrink-0 items-center justify-center rounded-full font-semibold ring-1 ring-inset ring-black/[0.04] ${sizes[size]} ${avatarColor(name)}`}
      aria-hidden="true"
    >
      {initials(name)}
    </span>
  )
}

export function Chip({
  children,
  tone = 'slate',
}: {
  children: ReactNode
  tone?: 'slate' | 'indigo' | 'emerald' | 'amber'
}) {
  const tones = {
    slate: 'bg-slate-100 text-slate-600',
    indigo: 'bg-indigo-50 text-indigo-700',
    emerald: 'bg-emerald-50 text-emerald-700',
    amber: 'bg-amber-50 text-amber-800',
  }
  return (
    <span className={`inline-flex items-center rounded-md px-1.5 py-0.5 text-[11px] font-medium ${tones[tone]}`}>
      {children}
    </span>
  )
}

export function Kbd({ children }: { children: ReactNode }) {
  return (
    <kbd className="inline-flex h-4 min-w-4 items-center justify-center rounded border border-line bg-white px-1 font-sans text-[9.5px] font-medium text-slate-400 shadow-[0_1px_0_rgba(9,9,11,0.04)]">
      {children}
    </kbd>
  )
}

export function Spinner({ className = 'h-5 w-5' }: { className?: string }) {
  return <Loader2 className={`animate-spin text-brand-500 ${className}`} />
}

export function Skeleton({ className = '' }: { className?: string }) {
  return <div className={`skeleton rounded-md ${className}`} />
}

export function LoadingBlock({ label = 'Loading workspace' }: { label?: string }) {
  return (
    <div className="flex flex-col items-center justify-center gap-3 py-20 text-[12.5px] text-slate-400">
      <div className="flex h-10 w-10 items-center justify-center rounded-xl border border-line bg-white shadow-card">
        <Spinner className="h-5 w-5" />
      </div>
      {label}
    </div>
  )
}

export function EmptyState({
  title,
  description,
  action,
}: {
  title: string
  description: string
  action?: ReactNode
}) {
  return (
    <div className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-slate-300 bg-white/70 px-6 py-16 text-center">
      <div className="mb-4 flex h-12 w-12 items-center justify-center rounded-2xl bg-brand-50 text-brand-500 ring-1 ring-brand-100">
        <Inbox className="h-5 w-5" />
      </div>
      <h3 className="text-[14px] font-semibold text-slate-900">{title}</h3>
      <p className="mt-1.5 max-w-sm text-[12.5px] leading-5 text-slate-500">{description}</p>
      {action && <div className="mt-5">{action}</div>}
    </div>
  )
}

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div className="flex flex-col items-center justify-center rounded-2xl border border-rose-100 bg-rose-50/60 px-6 py-14 text-center">
      <AlertCircle className="h-5 w-5 text-rose-500" />
      <p className="mt-3 max-w-md text-[12.5px] leading-5 text-rose-700">{message}</p>
      {onRetry && (
        <button
          type="button"
          onClick={onRetry}
          className="mt-4 rounded-lg bg-white px-3 py-1.5 text-[12px] font-medium text-rose-700 shadow-sm ring-1 ring-rose-200 transition hover:bg-rose-50"
        >
          Try again
        </button>
      )}
    </div>
  )
}

export function Modal({
  open,
  title,
  description,
  onClose,
  children,
  width = 'max-w-xl',
}: {
  open: boolean
  title: string
  description?: string
  onClose: () => void
  children: ReactNode
  width?: string
}) {
  useEffect(() => {
    if (!open) return
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose()
    }
    document.addEventListener('keydown', onKey)
    document.body.style.overflow = 'hidden'
    return () => {
      document.removeEventListener('keydown', onKey)
      document.body.style.overflow = ''
    }
  }, [open, onClose])

  if (!open) return null
  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center bg-slate-950/45 p-0 backdrop-blur-[3px] sm:items-center sm:p-6">
      <button type="button" aria-label="Close dialog" className="absolute inset-0 cursor-default" onClick={onClose} />
      <div
        role="dialog"
        aria-modal="true"
        aria-label={title}
        className={`animate-scale-in relative z-10 w-full ${width} overflow-hidden rounded-t-2xl border border-white/60 bg-white shadow-float sm:rounded-2xl`}
      >
        <div className="flex items-start justify-between gap-4 border-b border-line px-6 py-5">
          <div>
            <h2 className="text-[15px] font-semibold tracking-tight text-slate-900">{title}</h2>
            {description && <p className="mt-1 max-w-lg text-[12px] leading-5 text-slate-500">{description}</p>}
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-400 transition hover:bg-slate-100 hover:text-slate-600"
            aria-label="Close"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
        <div className="max-h-[80vh] overflow-y-auto px-6 py-5">{children}</div>
      </div>
    </div>
  )
}

export function Field({ label, hint, children }: { label: string; hint?: string; children: ReactNode }) {
  return (
    <label className="block">
      <span className="mb-1.5 flex items-baseline justify-between text-[11.5px] font-semibold text-slate-600">
        {label}
        {hint && <span className="font-normal text-slate-400">{hint}</span>}
      </span>
      {children}
    </label>
  )
}

export const inputClass =
  'w-full rounded-lg border border-line bg-white px-3 py-2 text-[13px] text-slate-800 shadow-[0_1px_2px_rgba(9,9,11,0.03)] outline-none transition placeholder:text-slate-400 focus:border-brand-400 focus:ring-4 focus:ring-brand-500/10 disabled:cursor-not-allowed disabled:bg-slate-50 disabled:text-slate-500'

export const buttonPrimary =
  'inline-flex items-center justify-center gap-2 rounded-lg bg-ink-950 px-3.5 py-2 text-[12.5px] font-semibold text-white shadow-[0_1px_2px_rgba(9,9,11,0.18),inset_0_1px_0_rgba(255,255,255,0.08)] transition hover:bg-ink-800 active:scale-[0.99] disabled:cursor-not-allowed disabled:opacity-50'

export const buttonSecondary =
  'inline-flex items-center justify-center gap-2 rounded-lg border border-line bg-white px-3.5 py-2 text-[12.5px] font-medium text-slate-700 shadow-[0_1px_2px_rgba(9,9,11,0.03)] transition hover:border-slate-300 hover:bg-slate-50 active:scale-[0.99] disabled:cursor-not-allowed disabled:opacity-50'

export const buttonGhost =
  'inline-flex items-center justify-center gap-2 rounded-lg px-2.5 py-2 text-[12.5px] font-medium text-slate-500 transition hover:bg-slate-100 hover:text-slate-800 disabled:cursor-not-allowed disabled:opacity-50'
