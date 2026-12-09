import { useState, type ReactNode } from 'react'
import { useQuery } from '@tanstack/react-query'
import {
  Activity,
  Bot,
  CheckCircle2,
  Clock3,
  Gauge,
  MessageSquare,
  ShieldCheck,
  Sparkles,
  TrendingUp,
} from 'lucide-react'
import { api } from '../lib/api'
import { formatMinutes } from '../lib/format'
import type { AnalyticsSummary } from '../lib/types'
import { ErrorState, LoadingBlock } from '../components/ui'

const RANGES = [7, 14, 30, 90]

const STATUS_COLORS: Record<string, string> = {
  OPEN: 'bg-emerald-500',
  PENDING: 'bg-amber-400',
  RESOLVED: 'bg-sky-500',
  CLOSED: 'bg-slate-400',
}

const PRIORITY_COLORS: Record<string, string> = {
  URGENT: 'bg-rose-500',
  HIGH: 'bg-amber-400',
  NORMAL: 'bg-sky-400',
  LOW: 'bg-slate-300',
}

export default function AnalyticsPage() {
  const [days, setDays] = useState(14)
  const query = useQuery({
    queryKey: ['analytics', 'summary', days],
    queryFn: () => api.analytics(days),
    refetchInterval: 60_000,
  })

  if (query.isPending) {
    return (
      <div className="mx-auto max-w-[1360px] px-4 py-10 sm:px-6 lg:px-8">
        <LoadingBlock label="Calculating workspace analytics" />
      </div>
    )
  }
  if (query.isError || !query.data) {
    return (
      <div className="mx-auto max-w-3xl px-4 py-10 sm:px-6 lg:px-8">
        <ErrorState
          message={query.error instanceof Error ? query.error.message : 'Analytics could not be loaded.'}
          onRetry={() => void query.refetch()}
        />
      </div>
    )
  }

  const data = query.data
  const aiCoverage = data.totalTickets === 0 ? 0 : Math.round((data.aiTriaged / data.totalTickets) * 100)
  const maxCategory = Math.max(1, ...data.volumeByCategory.map((item) => item.count))
  const statusTotal = data.statusBreakdown.reduce((sum, item) => sum + item.count, 0)
  const priorityMax = Math.max(1, ...data.priorityBreakdown.map((item) => item.count))
  const created = data.volumeByDay.reduce((sum, day) => sum + day.count, 0)

  return (
    <div className="mx-auto w-full max-w-[1360px] px-4 pb-16 pt-7 sm:px-6 lg:px-8">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <div className="flex items-center gap-2">
            <span className="flex h-5 w-5 items-center justify-center rounded-md border border-line bg-white shadow-sm">
              <Activity className="h-3 w-3 text-slate-500" />
            </span>
            <p className="text-[9.5px] font-semibold uppercase tracking-[0.18em] text-slate-400">Operational pulse</p>
          </div>
          <h2 className="mt-2 text-[29px] font-semibold leading-tight tracking-[-0.03em] text-slate-900">Analytics</h2>
          <p className="mt-1.5 max-w-2xl text-[12.5px] text-slate-500">
            {data.totalTickets} tickets in the workspace. Response and compliance metrics include all historical data.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <span className="hidden text-[10px] text-slate-400 sm:inline">Window</span>
          <div className="flex items-center gap-0.5 rounded-lg border border-line bg-white p-0.5 shadow-[0_1px_2px_rgba(9,9,11,0.03)]">
            {RANGES.map((range) => (
              <button
                key={range}
                type="button"
                onClick={() => setDays(range)}
                className={`rounded-md px-2.5 py-1.5 text-[11px] font-medium transition ${
                  days === range
                    ? 'bg-ink-950 text-white shadow-sm'
                    : 'text-slate-500 hover:bg-slate-50 hover:text-slate-800'
                }`}
              >
                {range}d
              </button>
            ))}
          </div>
        </div>
      </div>

      <div className="mt-6 grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <Kpi
          icon={<MessageSquare className="h-3.5 w-3.5" />}
          tone="text-brand-600 bg-brand-50"
          label="Active tickets"
          value={String(data.activeTickets)}
          hint={`${data.unassignedTickets} unassigned · ${data.breachedTickets} breached`}
        />
        <Kpi
          icon={<Clock3 className="h-3.5 w-3.5" />}
          tone="text-sky-600 bg-sky-50"
          label="Avg first response"
          value={formatMinutes(data.avgFirstResponseMinutes)}
          hint="Across all answered tickets"
        />
        <Kpi
          icon={<Gauge className="h-3.5 w-3.5" />}
          tone="text-emerald-600 bg-emerald-50"
          label="SLA compliance"
          value={`${data.slaCompliancePct}%`}
          hint={`${formatMinutes(data.avgResolutionMinutes)} avg resolution`}
        />
        <Kpi
          icon={<Bot className="h-3.5 w-3.5" />}
          tone="text-violet-600 bg-violet-50"
          label="AI coverage"
          value={`${aiCoverage}%`}
          hint={`${data.aiTriaged} auto-triaged · ${data.needsReview} need review`}
        />
      </div>

      <div className="mt-4 grid gap-4 xl:grid-cols-12">
        <section className="rounded-2xl border border-line bg-white p-5 shadow-card xl:col-span-8">
          <div className="flex flex-wrap items-start justify-between gap-2">
            <div>
              <h3 className="flex items-center gap-2 text-[12.5px] font-semibold text-slate-800">
                <TrendingUp className="h-3.5 w-3.5 text-brand-500" />
                Ticket volume
              </h3>
              <p className="mt-0.5 text-[10.5px] text-slate-400">New conversations per day over the last {days} days</p>
            </div>
            <span className="rounded-full border border-line bg-[#fafafb] px-2 py-1 text-[10px] font-medium tabular-nums text-slate-500">
              {created} created
            </span>
          </div>
          <VolumeChart data={data.volumeByDay} />
        </section>

        <section className="rounded-2xl border border-line bg-white p-5 shadow-card xl:col-span-4">
          <h3 className="flex items-center gap-2 text-[12.5px] font-semibold text-slate-800">
            <ShieldCheck className="h-3.5 w-3.5 text-emerald-500" />
            SLA health
          </h3>
          <div className="mt-5 flex items-center gap-5">
            <ComplianceRing value={data.slaCompliancePct} />
            <div className="min-w-0 flex-1 space-y-3 text-[10.5px]">
              <div className="border-b border-line/70 pb-2.5">
                <p className="text-slate-400">Active breaches</p>
                <p className="mt-0.5 text-[18px] font-semibold tracking-[-0.02em] text-slate-900">{data.breachedTickets}</p>
              </div>
              <div className="border-b border-line/70 pb-2.5">
                <p className="text-slate-400">First response</p>
                <p className="mt-0.5 text-[14px] font-semibold text-slate-900">{formatMinutes(data.avgFirstResponseMinutes)}</p>
              </div>
              <div>
                <p className="text-slate-400">Resolution</p>
                <p className="mt-0.5 text-[14px] font-semibold text-slate-900">{formatMinutes(data.avgResolutionMinutes)}</p>
              </div>
            </div>
          </div>
          <p className="mt-4 border-t border-line/70 pt-3 text-[9.5px] leading-4 text-slate-400">
            Compliance is measured on resolved and closed tickets. Active breaches are excluded from the score until
            they are resolved.
          </p>
        </section>

        <section className="rounded-2xl border border-line bg-white p-5 shadow-card xl:col-span-7">
          <div className="flex items-start justify-between">
            <div>
              <h3 className="flex items-center gap-2 text-[12.5px] font-semibold text-slate-800">
                <Activity className="h-3.5 w-3.5 text-brand-500" />
                Volume by category
              </h3>
              <p className="mt-0.5 text-[10.5px] text-slate-400">What customers are contacting you about</p>
            </div>
            <span className="text-[9.5px] text-slate-400">last {days} days</span>
          </div>
          {data.volumeByCategory.length === 0 ? (
            <p className="mt-8 text-center text-[11.5px] text-slate-400">No tickets in this window.</p>
          ) : (
            <div className="mt-5 space-y-3">
              {data.volumeByCategory.map((item) => (
                <div key={item.category} className="group flex items-center gap-3">
                  <span className="w-[88px] truncate text-[10.5px] font-medium capitalize text-slate-600">
                    {item.category.replace('_', ' ')}
                  </span>
                  <div className="h-1.5 flex-1 overflow-hidden rounded-full bg-slate-100">
                    <div
                      className="h-full rounded-full bg-gradient-to-r from-brand-400 to-brand-600 transition-all group-hover:from-brand-500 group-hover:to-violet-500"
                      style={{ width: `${Math.max(3, (item.count / maxCategory) * 100)}%` }}
                    />
                  </div>
                  <span className="w-6 text-right text-[10px] tabular-nums text-slate-500">{item.count}</span>
                </div>
              ))}
            </div>
          )}
        </section>

        <section className="relative overflow-hidden rounded-2xl bg-ink-950 p-5 text-white shadow-card xl:col-span-5">
          <div className="pointer-events-none absolute -right-16 -top-20 h-56 w-56 rounded-full bg-violet-500/20 blur-[70px]" />
          <div className="pointer-events-none absolute -bottom-24 -left-10 h-48 w-48 rounded-full bg-brand-500/20 blur-[70px]" />
          <div className="relative">
            <div className="flex items-start justify-between">
              <h3 className="flex items-center gap-2 text-[12.5px] font-semibold text-white/90">
                <Sparkles className="h-3.5 w-3.5 text-violet-300" />
                AI quality
              </h3>
              <span className="rounded-full border border-white/10 bg-white/[0.04] px-2 py-0.5 text-[9px] font-medium text-white/40">
                guardrail 75%
              </span>
            </div>
            <div className="mt-5 flex items-end justify-between">
              <div>
                <p className="text-[34px] font-semibold leading-9 tracking-[-0.03em] tabular-nums">
                  {Math.round(data.aiAvgConfidence * 100)}%
                </p>
                <p className="mt-1 text-[10px] text-white/35">average confidence</p>
              </div>
              <div className="flex items-center gap-1.5 text-[9.5px] text-emerald-300/80">
                <span className="h-1 w-1 rounded-full bg-emerald-400" />
                grounded responses
              </div>
            </div>
            <div className="mt-3 h-1.5 overflow-hidden rounded-full bg-white/[0.08]">
              <div
                className={`h-full rounded-full ${
                  data.aiAvgConfidence >= 0.75 ? 'bg-gradient-to-r from-emerald-400 to-teal-300' : 'bg-amber-400'
                }`}
                style={{ width: `${Math.max(3, Math.round(data.aiAvgConfidence * 100))}%` }}
              />
            </div>
            <div className="mt-4 grid grid-cols-2 gap-2">
              <div className="rounded-lg border border-white/[0.07] bg-white/[0.04] px-3 py-2.5">
                <p className="text-[19px] font-semibold tabular-nums text-white/90">{data.aiTriaged}</p>
                <p className="mt-0.5 text-[9.5px] text-white/35">auto-triaged</p>
              </div>
              <div className="rounded-lg border border-white/[0.07] bg-white/[0.04] px-3 py-2.5">
                <p className="text-[19px] font-semibold tabular-nums text-white/90">{data.needsReview}</p>
                <p className="mt-0.5 text-[9.5px] text-white/35">need review</p>
              </div>
            </div>
            <p className="mt-3 text-[9.5px] leading-[1.6] text-white/30">
              Low-confidence outputs are routed to humans, never auto-sent. Every suggestion carries knowledge-base
              citations.
            </p>
          </div>
        </section>

        <section className="rounded-2xl border border-line bg-white shadow-card xl:col-span-12">
          <div className="grid sm:grid-cols-2 sm:divide-x sm:divide-line">
            <div className="p-5">
              <h3 className="text-[12.5px] font-semibold text-slate-800">Status mix</h3>
              <div className="mt-4 flex h-2 overflow-hidden rounded-full bg-slate-100">
                {data.statusBreakdown.map((item) => {
                  const share = statusTotal === 0 ? 0 : (item.count / statusTotal) * 100
                  if (share === 0) return null
                  return (
                    <div
                      key={item.status}
                      className={STATUS_COLORS[item.status] ?? 'bg-slate-300'}
                      style={{ width: `${share}%` }}
                      title={`${item.status}: ${item.count}`}
                    />
                  )
                })}
              </div>
              <div className="mt-4 grid grid-cols-2 gap-x-6 gap-y-2">
                {data.statusBreakdown.map((item) => (
                  <div key={item.status} className="flex items-center gap-2 text-[10.5px]">
                    <span className={`h-1.5 w-1.5 rounded-full ${STATUS_COLORS[item.status] ?? 'bg-slate-300'}`} />
                    <span className="capitalize text-slate-500">{item.status.toLowerCase()}</span>
                    <span className="ml-auto tabular-nums text-slate-400">{item.count}</span>
                  </div>
                ))}
              </div>
            </div>

            <div className="border-t border-line p-5 sm:border-t-0">
              <h3 className="text-[12.5px] font-semibold text-slate-800">Priority load</h3>
              <div className="mt-4 space-y-2.5">
                {data.priorityBreakdown.map((item) => (
                  <div key={item.priority} className="flex items-center gap-2.5">
                    <span className="w-12 text-[9.5px] font-semibold uppercase tracking-wide text-slate-400">
                      {item.priority}
                    </span>
                    <div className="h-1.5 flex-1 overflow-hidden rounded-full bg-slate-100">
                      <div
                        className={`h-full rounded-full ${PRIORITY_COLORS[item.priority] ?? 'bg-slate-300'}`}
                        style={{ width: `${Math.max(2, (item.count / priorityMax) * 100)}%` }}
                      />
                    </div>
                    <span className="w-6 text-right text-[10px] tabular-nums text-slate-400">{item.count}</span>
                  </div>
                ))}
              </div>
              <p className="mt-3 text-[9.5px] leading-4 text-slate-400">
                Priority is set by AI triage and can be overridden by an agent on the ticket.
              </p>
            </div>
          </div>
        </section>
      </div>

      <p className="mt-4 flex items-center justify-center gap-1.5 text-[10px] text-slate-400">
        <CheckCircle2 className="h-3 w-3 text-emerald-500" />
        Metrics are computed live from the tenant-scoped ticket table — no warehouse sync required.
      </p>
    </div>
  )
}

function Kpi({
  icon,
  tone,
  label,
  value,
  hint,
}: {
  icon: ReactNode
  tone: string
  label: string
  value: string
  hint: string
}) {
  return (
    <div className="group rounded-2xl border border-line bg-white p-4 shadow-card transition hover:border-slate-300">
      <div className="flex items-center justify-between">
        <span className="text-[9.5px] font-semibold uppercase tracking-[0.12em] text-slate-400">{label}</span>
        <span className={`flex h-7 w-7 items-center justify-center rounded-lg ${tone}`}>{icon}</span>
      </div>
      <p className="mt-3 text-[26px] font-semibold leading-7 tracking-[-0.03em] tabular-nums text-slate-900">{value}</p>
      <p className="mt-1 truncate text-[10px] text-slate-400">{hint}</p>
    </div>
  )
}

function ComplianceRing({ value }: { value: number }) {
  const clamped = Math.max(0, Math.min(100, value))
  const size = 116
  const radius = 46
  const circumference = 2 * Math.PI * radius
  const offset = circumference - (clamped / 100) * circumference
  const color = clamped >= 90 ? '#10b981' : clamped >= 70 ? '#f59e0b' : '#f43f5e'
  return (
    <div className="relative h-[116px] w-[116px] shrink-0">
      <svg viewBox={`0 0 ${size} ${size}`} className="h-full w-full -rotate-90">
        <circle cx={size / 2} cy={size / 2} r={radius} fill="none" stroke="#f1f2f6" strokeWidth="9" />
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke={color}
          strokeWidth="9"
          strokeLinecap="round"
          strokeDasharray={circumference}
          strokeDashoffset={offset}
        />
      </svg>
      <div className="absolute inset-0 flex flex-col items-center justify-center">
        <span className="text-[25px] font-semibold tracking-[-0.03em] tabular-nums text-slate-900">
          {Math.round(clamped)}%
        </span>
        <span className="mt-0.5 text-[8px] font-semibold uppercase tracking-[0.16em] text-slate-400">met</span>
      </div>
    </div>
  )
}

function smoothPath(points: { x: number; y: number }[]): string {
  if (points.length === 0) return ''
  if (points.length === 1) return `M ${points[0].x},${points[0].y}`
  let path = `M ${points[0].x},${points[0].y}`
  for (let index = 0; index < points.length - 1; index += 1) {
    const p0 = points[index - 1] ?? points[index]
    const p1 = points[index]
    const p2 = points[index + 1]
    const p3 = points[index + 2] ?? p2
    const cp1x = p1.x + (p2.x - p0.x) / 6
    const cp1y = p1.y + (p2.y - p0.y) / 6
    const cp2x = p2.x - (p3.x - p1.x) / 6
    const cp2y = p2.y - (p3.y - p1.y) / 6
    path += ` C ${cp1x.toFixed(1)},${cp1y.toFixed(1)} ${cp2x.toFixed(1)},${cp2y.toFixed(1)} ${p2.x.toFixed(1)},${p2.y.toFixed(1)}`
  }
  return path
}

function VolumeChart({ data }: { data: AnalyticsSummary['volumeByDay'] }) {
  if (data.length === 0) {
    return <div className="flex h-56 items-center justify-center text-[11.5px] text-slate-400">No volume data.</div>
  }
  const width = 760
  const height = 240
  const pad = { top: 20, right: 14, bottom: 30, left: 32 }
  const plotW = width - pad.left - pad.right
  const plotH = height - pad.top - pad.bottom
  const max = Math.max(1, ...data.map((day) => day.count))
  const step = data.length > 1 ? plotW / (data.length - 1) : plotW
  const labelEvery = Math.max(1, Math.ceil(data.length / 7))
  const gridLines = [0, 0.25, 0.5, 0.75, 1]

  const points = data.map((day, index) => ({
    x: pad.left + index * step,
    y: pad.top + plotH - (day.count / max) * plotH,
    count: day.count,
    date: day.date,
  }))
  const line = smoothPath(points)
  const area = `${line} L${pad.left + plotW},${pad.top + plotH} L${pad.left},${pad.top + plotH} Z`

  return (
    <svg viewBox={`0 0 ${width} ${height}`} className="mt-5 w-full" role="img" aria-label="Ticket volume by day">
      <defs>
        <linearGradient id="volumeArea" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#6366f1" stopOpacity="0.24" />
          <stop offset="70%" stopColor="#6366f1" stopOpacity="0.04" />
          <stop offset="100%" stopColor="#6366f1" stopOpacity="0" />
        </linearGradient>
        <linearGradient id="volumeLine" x1="0" y1="0" x2="1" y2="0">
          <stop offset="0%" stopColor="#818cf8" />
          <stop offset="100%" stopColor="#5145e5" />
        </linearGradient>
      </defs>
      {gridLines.map((position) => {
        const y = pad.top + plotH * position
        const value = Math.round(max * (1 - position))
        return (
          <g key={position}>
            <line
              x1={pad.left}
              x2={width - pad.right}
              y1={y}
              y2={y}
              stroke="#eef0f4"
              strokeWidth="1"
              strokeDasharray={position === 1 ? '0' : '3 5'}
            />
            <text x={pad.left - 7} y={y + 3} textAnchor="end" className="fill-slate-400 text-[8px]">
              {value}
            </text>
          </g>
        )
      })}
      <path d={area} fill="url(#volumeArea)" />
      <path d={line} fill="none" stroke="url(#volumeLine)" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
      {points.map((point, index) => {
        const showLabel = index % labelEvery === 0 || index === points.length - 1
        const date = new Date(`${point.date}T00:00:00Z`)
        return (
          <g key={point.date}>
            <circle cx={point.x} cy={point.y} r="2.4" fill="#fff" stroke="#6366f1" strokeWidth="1.5">
              <title>{`${date.toLocaleDateString('en', { day: 'numeric', month: 'short' })}: ${point.count} tickets`}</title>
            </circle>
            {showLabel && (
              <text x={point.x} y={height - 10} textAnchor="middle" className="fill-slate-400 text-[8px]">
                {date.toLocaleDateString('en', { day: 'numeric', month: 'short' })}
              </text>
            )}
          </g>
        )
      })}
    </svg>
  )
}
