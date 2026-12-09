import { useMemo, useState, type FormEvent, type ReactNode } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  AlertTriangle,
  ArrowLeft,
  BookOpen,
  CheckCircle2,
  Clock3,
  Copy,
  CornerDownLeft,
  Loader2,
  Lock,
  Mail,
  MessageSquare,
  RotateCcw,
  Send,
  ShieldCheck,
  SlidersHorizontal,
  Sparkles,
  UserPlus,
} from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { formatDateTime, humanize, timeAgo } from '../lib/format'
import type { Comment, TicketDetail, TicketStatus } from '../lib/types'
import {
  Avatar,
  ErrorState,
  LoadingBlock,
  PriorityBadge,
  StatusBadge,
  TriageBadge,
  buttonPrimary,
  buttonSecondary,
} from '../components/ui'
import { useToast } from '../components/Toast'

export default function TicketPage() {
  const { id = '' } = useParams()
  const { user, tenant } = useAuth()
  const { toast } = useToast()
  const queryClient = useQueryClient()
  const [replyBody, setReplyBody] = useState('')
  const [internal, setInternal] = useState(false)

  const ticketQuery = useQuery({
    queryKey: ['ticket', id],
    queryFn: () => api.getTicket(id),
    enabled: Boolean(id),
    refetchInterval: 30_000,
  })
  const usersQuery = useQuery({ queryKey: ['users'], queryFn: api.listUsers })

  const users = useMemo(() => new Map((usersQuery.data ?? []).map((member) => [member.id, member])), [usersQuery.data])

  const invalidate = (detail?: TicketDetail) => {
    if (detail) queryClient.setQueryData(['ticket', id], detail)
    queryClient.invalidateQueries({ queryKey: ['tickets'] })
    queryClient.invalidateQueries({ queryKey: ['analytics'] })
    queryClient.invalidateQueries({ queryKey: ['audit'] })
  }

  const updateMutation = useMutation({
    mutationFn: (patch: Parameters<typeof api.updateTicket>[1]) => api.updateTicket(id, patch),
    onSuccess: (detail) => {
      invalidate(detail)
      toast('Ticket updated.')
    },
    onError: (error: Error) => toast(error.message, 'error'),
  })

  const replyMutation = useMutation({
    mutationFn: () => api.reply(id, replyBody, internal),
    onSuccess: () => {
      setReplyBody('')
      queryClient.invalidateQueries({ queryKey: ['ticket', id] })
      queryClient.invalidateQueries({ queryKey: ['tickets'] })
      toast(internal ? 'Internal note added — not visible to the customer.' : 'Reply sent and queued for email delivery.')
    },
    onError: (error: Error) => toast(error.message, 'error'),
  })

  const triageMutation = useMutation({
    mutationFn: () => api.retriage(id),
    onSuccess: (detail) => {
      invalidate(detail)
      toast('AI triage re-run complete.')
    },
    onError: (error: Error) => toast(error.message, 'error'),
  })

  if (ticketQuery.isPending) {
    return (
      <div className="mx-auto max-w-[1360px] px-4 py-8 sm:px-6 lg:px-8">
        <LoadingBlock label="Opening conversation" />
      </div>
    )
  }
  if (ticketQuery.isError || !ticketQuery.data) {
    return (
      <div className="mx-auto max-w-3xl px-4 py-10 sm:px-6">
        <ErrorState
          message={ticketQuery.error instanceof Error ? ticketQuery.error.message : 'This ticket could not be loaded.'}
          onRetry={() => void ticketQuery.refetch()}
        />
        <div className="mt-4 text-center">
          <Link to="/" className="text-[12px] font-medium text-brand-600 hover:underline">
            Back to the inbox
          </Link>
        </div>
      </div>
    )
  }

  const detail = ticketQuery.data
  const ticket = detail.ticket
  const sla = detail.sla
  const canManage = user?.role === 'ADMIN' || user?.role === 'AGENT'
  const isClosed = ticket.status === 'CLOSED'
  const assignee = ticket.assigneeId ? users.get(ticket.assigneeId) : undefined
  const ai = detail.ai
  const timelineComments = detail.comments.filter((comment) => comment.body !== detail.description || comment.authorType !== 'CUSTOMER')

  function submitReply(event: FormEvent) {
    event.preventDefault()
    if (!replyBody.trim()) return
    replyMutation.mutate()
  }

  function copyId() {
    void navigator.clipboard?.writeText(ticket.id).then(
      () => toast('Ticket ID copied.'),
      () => toast('Could not access the clipboard.', 'error'),
    )
  }

  return (
    <div className="mx-auto w-full max-w-[1360px] px-4 pb-16 pt-5 sm:px-6 lg:px-8">
      <div className="flex items-center justify-between gap-3">
        <Link
          to="/"
          className="group inline-flex items-center gap-1.5 text-[11.5px] font-medium text-slate-500 transition hover:text-slate-900"
        >
          <span className="flex h-6 w-6 items-center justify-center rounded-md border border-line bg-white shadow-sm transition group-hover:border-slate-300">
            <ArrowLeft className="h-3 w-3" />
          </span>
          Shared inbox
        </Link>
        <div className="flex items-center gap-2 text-[10px] text-slate-400">
          <span className="font-mono">#{ticket.id.slice(0, 8)}</span>
          <button
            type="button"
            onClick={copyId}
            className="rounded p-1 text-slate-400 transition hover:bg-white hover:text-slate-600"
            aria-label="Copy ticket ID"
            title="Copy ticket ID"
          >
            <Copy className="h-3 w-3" />
          </button>
          <span className="hidden h-3 w-px bg-line sm:block" />
          <span className="hidden sm:inline">Opened {formatDateTime(ticket.createdAt)}</span>
        </div>
      </div>

      <div className="mt-4 flex flex-wrap items-start justify-between gap-4">
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-1.5">
            <StatusBadge status={ticket.status} />
            <PriorityBadge priority={ticket.priority} />
            <TriageBadge status={ticket.triageStatus} confidence={ticket.aiConfidence} />
            {ticket.tags.map((tag) => (
              <span
                key={tag}
                className="rounded-md border border-line bg-white px-1.5 py-[3px] text-[10px] text-slate-500"
              >
                {tag}
              </span>
            ))}
          </div>
          <h2 className="mt-2.5 max-w-4xl text-[25px] font-semibold leading-[1.2] tracking-[-0.03em] text-slate-900">
            {ticket.subject}
          </h2>
          <p className="mt-2 flex flex-wrap items-center gap-x-2 gap-y-1 text-[11.5px] text-slate-500">
            <span className="inline-flex items-center gap-1.5">
              <Avatar name={ticket.requesterName} size="sm" />
              <span className="font-medium text-slate-700">{ticket.requesterName}</span>
            </span>
            <span className="text-slate-300">·</span>
            <span>{ticket.requesterEmail}</span>
            <span className="text-slate-300">·</span>
            <span className="inline-flex items-center gap-1">
              <Mail className="h-3 w-3 text-slate-400" />
              via {humanize(ticket.source)}
            </span>
            <span className="text-slate-300">·</span>
            <span>opened {timeAgo(ticket.createdAt)}</span>
          </p>
        </div>

        {canManage && (
          <div className="flex shrink-0 items-center gap-2">
            <button
              type="button"
              className={buttonSecondary}
              disabled={triageMutation.isPending}
              onClick={() => triageMutation.mutate()}
            >
              {triageMutation.isPending ? (
                <Loader2 className="h-3.5 w-3.5 animate-spin" />
              ) : (
                <Sparkles className="h-3.5 w-3.5 text-violet-500" />
              )}
              Re-run triage
            </button>
            <button
              type="button"
              className={buttonPrimary}
              disabled={updateMutation.isPending}
              onClick={() =>
                updateMutation.mutate({ status: isClosed || ticket.status === 'RESOLVED' ? 'OPEN' : 'RESOLVED' })
              }
            >
              {isClosed || ticket.status === 'RESOLVED' ? (
                <>
                  <RotateCcw className="h-3.5 w-3.5" />
                  Reopen
                </>
              ) : (
                <>
                  <CheckCircle2 className="h-3.5 w-3.5" />
                  Resolve
                </>
              )}
            </button>
          </div>
        )}
      </div>

      {canManage && !ticket.assigneeId && (
        <div className="mt-4 flex flex-wrap items-center gap-3 rounded-xl border border-amber-200/80 bg-gradient-to-r from-amber-50 to-white px-4 py-3 text-[12px] text-amber-900">
          <span className="flex h-7 w-7 items-center justify-center rounded-lg bg-amber-100 text-amber-700">
            <UserPlus className="h-3.5 w-3.5" />
          </span>
          <span className="flex-1">
            This conversation has no owner. Assign it so the first-response clock has an accountable agent.
          </span>
          <button
            type="button"
            onClick={() => user && updateMutation.mutate({ assigneeId: user.id })}
            className="rounded-lg bg-white px-2.5 py-1 text-[11.5px] font-semibold text-amber-800 shadow-sm ring-1 ring-amber-200 transition hover:bg-amber-50"
          >
            Assign to me
          </button>
        </div>
      )}

      <div className="mt-5 grid gap-5 lg:grid-cols-[minmax(0,1fr)_350px] xl:grid-cols-[minmax(0,1fr)_370px]">
        <div className="space-y-4">
          <section className="overflow-hidden rounded-2xl border border-line bg-white shadow-card">
            <div className="flex items-center justify-between border-b border-line/80 px-5 py-3.5">
              <h3 className="flex items-center gap-2 text-[12.5px] font-semibold text-slate-800">
                <MessageSquare className="h-3.5 w-3.5 text-slate-400" />
                Conversation
                <span className="rounded-full bg-slate-100 px-1.5 py-0.5 text-[9.5px] font-semibold tabular-nums text-slate-500">
                  {detail.comments.length + 1}
                </span>
              </h3>
              <span className="flex items-center gap-1.5 text-[10.5px] text-slate-400">
                <Mail className="h-3 w-3" />
                {humanize(ticket.source)}
              </span>
            </div>

            <div className="space-y-5 px-5 py-5">
              <article className="flex gap-3">
                <Avatar name={ticket.requesterName} />
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="text-[12.5px] font-semibold text-slate-900">{ticket.requesterName}</span>
                    <span className="rounded bg-slate-100 px-1.5 py-0.5 text-[9.5px] font-medium text-slate-500">
                      Customer
                    </span>
                    <span className="text-[10px] text-slate-400">{formatDateTime(ticket.createdAt)}</span>
                  </div>
                  <div className="mt-2 rounded-2xl rounded-tl-md border border-line bg-[#fafafb] px-4 py-3.5">
                    <p className="prose-ticket text-[12.5px] leading-[1.75] text-slate-700">{detail.description}</p>
                  </div>
                </div>
              </article>

              <TriageCard
                detail={detail}
                canManage={canManage}
                pending={triageMutation.isPending}
                onRetriage={() => triageMutation.mutate()}
                onUseDraft={(draft) => {
                  setInternal(false)
                  setReplyBody(draft)
                  document.getElementById('reply-box')?.scrollIntoView({ behavior: 'smooth', block: 'center' })
                  window.setTimeout(() => document.getElementById('reply-box')?.focus(), 350)
                }}
              />

              {timelineComments.map((comment) => (
                <CommentBubble key={comment.id} comment={comment} />
              ))}

              {detail.comments.length === 0 && (
                <p className="text-center text-[10.5px] text-slate-400">
                  No agent replies yet — the AI draft is ready for review below.
                </p>
              )}
            </div>

            <div className="border-t border-line/80 bg-[#fafafb]/70 px-4 py-3.5 sm:px-5">
              {isClosed ? (
                <div className="flex items-center gap-2 rounded-lg border border-line bg-white px-3 py-2.5 text-[11.5px] text-slate-500">
                  <Lock className="h-3.5 w-3.5 text-slate-400" />
                  This ticket is closed. Reopen it to send a reply.
                </div>
              ) : (
                <form onSubmit={submitReply}>
                  <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
                    <div className="flex rounded-lg border border-line bg-white p-0.5 shadow-[0_1px_2px_rgba(9,9,11,0.03)]">
                      <button
                        type="button"
                        onClick={() => setInternal(false)}
                        className={`flex items-center gap-1.5 rounded-md px-2.5 py-1 text-[10.5px] font-medium transition ${
                          !internal ? 'bg-brand-50 text-brand-700' : 'text-slate-500 hover:text-slate-800'
                        }`}
                      >
                        <Send className="h-2.5 w-2.5" />
                        Public reply
                      </button>
                      <button
                        type="button"
                        onClick={() => setInternal(true)}
                        className={`flex items-center gap-1.5 rounded-md px-2.5 py-1 text-[10.5px] font-medium transition ${
                          internal ? 'bg-amber-50 text-amber-800' : 'text-slate-500 hover:text-slate-800'
                        }`}
                      >
                        <Lock className="h-2.5 w-2.5" />
                        Internal note
                      </button>
                    </div>
                    <div className="flex items-center gap-2">
                      {ai.suggestedReply && !internal && canManage && (
                        <button
                          type="button"
                          onClick={() => setReplyBody(ai.suggestedReply ?? '')}
                          className="inline-flex items-center gap-1.5 rounded-md px-2 py-1 text-[10.5px] font-medium text-violet-600 transition hover:bg-violet-50"
                        >
                          <Sparkles className="h-3 w-3" />
                          Insert AI draft
                        </button>
                      )}
                      <span className="hidden items-center gap-1 text-[9.5px] text-slate-400 sm:flex">
                        <CornerDownLeft className="h-2.5 w-2.5" />
                        {navigator.platform.toLowerCase().includes('mac') ? '⌘' : 'Ctrl'} + Enter
                      </span>
                    </div>
                  </div>
                  <textarea
                    id="reply-box"
                    value={replyBody}
                    onChange={(event) => setReplyBody(event.target.value)}
                    onKeyDown={(event) => {
                      if ((event.metaKey || event.ctrlKey) && event.key === 'Enter') {
                        event.preventDefault()
                        if (replyBody.trim() && canManage) replyMutation.mutate()
                      }
                    }}
                    placeholder={internal ? 'Add context for your teammates…' : `Reply to ${ticket.requesterName.split(' ')[0]}…`}
                    disabled={!canManage || replyMutation.isPending}
                    className={`min-h-[110px] w-full resize-y rounded-xl border bg-white px-3.5 py-3 text-[12.5px] leading-6 text-slate-700 shadow-[0_1px_2px_rgba(9,9,11,0.03)] outline-none transition placeholder:text-slate-400 focus:ring-4 disabled:bg-slate-50 ${
                      internal
                        ? 'border-amber-200 focus:border-amber-300 focus:ring-amber-500/10'
                        : 'border-line focus:border-brand-400 focus:ring-brand-500/10'
                    }`}
                  />
                  <div className="mt-2.5 flex flex-wrap items-center justify-between gap-2">
                    <p className="text-[10px] text-slate-400">
                      {internal
                        ? 'Internal notes are visible to agents and stored in the audit trail.'
                        : `Sends an email to ${ticket.requesterEmail} and records the first response.`}
                    </p>
                    <button
                      type="submit"
                      disabled={!canManage || replyMutation.isPending || !replyBody.trim()}
                      className={buttonPrimary}
                    >
                      {replyMutation.isPending ? (
                        <Loader2 className="h-3.5 w-3.5 animate-spin" />
                      ) : internal ? (
                        <Lock className="h-3.5 w-3.5" />
                      ) : (
                        <Send className="h-3.5 w-3.5" />
                      )}
                      {internal ? 'Add note' : 'Send reply'}
                    </button>
                  </div>
                </form>
              )}
            </div>
          </section>
        </div>

        <aside className="space-y-4 lg:sticky lg:top-[80px] lg:self-start">
          <section className="rounded-2xl border border-line bg-white shadow-card">
            <div className="flex items-center justify-between border-b border-line/80 px-4 py-3">
              <h3 className="flex items-center gap-1.5 text-[10px] font-semibold uppercase tracking-[0.14em] text-slate-400">
                <SlidersHorizontal className="h-3 w-3" />
                Properties
              </h3>
              {updateMutation.isPending && <Loader2 className="h-3 w-3 animate-spin text-slate-400" />}
            </div>
            <div className="px-4 py-1">
              <PropertyRow label="Status">
                <select
                  className="max-w-[160px] cursor-pointer rounded-md border border-transparent bg-transparent px-1.5 py-1 text-right text-[11.5px] font-medium text-slate-700 outline-none transition hover:border-line hover:bg-slate-50 focus:border-brand-300 focus:bg-white"
                  disabled={!canManage || updateMutation.isPending}
                  value={ticket.status}
                  onChange={(event) => updateMutation.mutate({ status: event.target.value as TicketStatus })}
                >
                  <option value="OPEN">Open</option>
                  <option value="PENDING">Pending</option>
                  <option value="RESOLVED">Resolved</option>
                  <option value="CLOSED">Closed</option>
                </select>
              </PropertyRow>
              <PropertyRow label="Priority">
                <select
                  className="max-w-[160px] cursor-pointer rounded-md border border-transparent bg-transparent px-1.5 py-1 text-right text-[11.5px] font-medium text-slate-700 outline-none transition hover:border-line hover:bg-slate-50 focus:border-brand-300 focus:bg-white"
                  disabled={!canManage || updateMutation.isPending}
                  value={ticket.priority}
                  onChange={(event) => updateMutation.mutate({ priority: event.target.value })}
                >
                  <option value="LOW">Low</option>
                  <option value="NORMAL">Normal</option>
                  <option value="HIGH">High</option>
                  <option value="URGENT">Urgent</option>
                </select>
              </PropertyRow>
              <PropertyRow label="Assignee">
                <select
                  className="max-w-[190px] cursor-pointer rounded-md border border-transparent bg-transparent px-1.5 py-1 text-right text-[11.5px] font-medium text-slate-700 outline-none transition hover:border-line hover:bg-slate-50 focus:border-brand-300 focus:bg-white"
                  disabled={!canManage || updateMutation.isPending}
                  value={ticket.assigneeId ?? ''}
                  onChange={(event) => {
                    const value = event.target.value
                    updateMutation.mutate(value ? { assigneeId: value } : { assigneeId: null, unassign: true })
                  }}
                >
                  <option value="">Unassigned</option>
                  {(usersQuery.data ?? [])
                    .filter((member) => member.active && member.role !== 'VIEWER')
                    .map((member) => (
                      <option key={member.id} value={member.id}>
                        {member.name}
                      </option>
                    ))}
                </select>
              </PropertyRow>
              <PropertyRow label="Category">
                <span className="inline-flex items-center rounded-md bg-slate-100 px-1.5 py-0.5 text-[10.5px] font-medium capitalize text-slate-600">
                  {humanize(ticket.category)}
                </span>
              </PropertyRow>
              <PropertyRow label="Sentiment">
                <span
                  className={`text-[11px] font-medium ${
                    ticket.sentiment === 'negative'
                      ? 'text-rose-600'
                      : ticket.sentiment === 'positive'
                        ? 'text-emerald-600'
                        : 'text-slate-400'
                  }`}
                >
                  {ticket.sentiment ? humanize(ticket.sentiment) : 'Unscored'}
                </span>
              </PropertyRow>
              <PropertyRow label="Source">
                <span className="text-[11px] font-medium text-slate-600">{humanize(ticket.source)}</span>
              </PropertyRow>
              {ticket.tags.length > 0 && (
                <div className="py-2.5">
                  <p className="text-[10.5px] text-slate-400">Tags</p>
                  <div className="mt-1.5 flex flex-wrap gap-1">
                    {ticket.tags.map((tag) => (
                      <span key={tag} className="rounded bg-slate-100 px-1.5 py-0.5 text-[9.5px] text-slate-500">
                        {tag}
                      </span>
                    ))}
                  </div>
                </div>
              )}
            </div>
            {assignee && (
              <div className="mx-4 mb-4 flex items-center gap-2 rounded-lg border border-line bg-[#fafafb] px-2.5 py-2 text-[11px] text-slate-600">
                <Avatar name={assignee.name} size="sm" />
                <span className="flex-1 truncate">{assignee.name}</span>
                <span className="text-[9px] uppercase tracking-wide text-slate-400">{assignee.role}</span>
              </div>
            )}
          </section>

          <section className="rounded-2xl border border-line bg-white p-4 shadow-card">
            <div className="flex items-center justify-between">
              <h3 className="flex items-center gap-1.5 text-[10px] font-semibold uppercase tracking-[0.14em] text-slate-400">
                <ShieldCheck className="h-3 w-3" />
                SLA guardrails
              </h3>
              <span
                className={`rounded-full px-2 py-0.5 text-[9.5px] font-semibold ${
                  sla.state === 'BREACHED'
                    ? 'bg-rose-50 text-rose-600'
                    : sla.state === 'AT_RISK'
                      ? 'bg-amber-50 text-amber-700'
                      : sla.state === 'MET'
                        ? 'bg-emerald-50 text-emerald-700'
                        : 'bg-slate-100 text-slate-500'
                }`}
              >
                {humanize(sla.state)}
              </span>
            </div>
            <div className="mt-4 space-y-4">
              <SlaTimer
                label="First response"
                dueAt={sla.firstResponseDueAt}
                createdAt={ticket.createdAt}
                metAt={sla.firstRespondedAt}
                breached={sla.firstResponseBreached}
                done={Boolean(sla.firstRespondedAt)}
              />
              <SlaTimer
                label="Resolution"
                dueAt={sla.resolutionDueAt}
                createdAt={ticket.createdAt}
                metAt={sla.resolvedAt}
                breached={sla.resolutionBreached}
                done={Boolean(sla.resolvedAt)}
              />
            </div>
            <p className="mt-4 flex items-center gap-1.5 border-t border-line/70 pt-3 text-[9.5px] text-slate-400">
              <Clock3 className="h-3 w-3" />
              Business hours · {tenant?.timezone ?? 'tenant timezone'} · Mon–Fri
            </p>
          </section>

          <section className="rounded-2xl border border-line bg-white p-4 shadow-card">
            <h3 className="text-[10px] font-semibold uppercase tracking-[0.14em] text-slate-400">Details</h3>
            <dl className="mt-3 space-y-2.5 text-[10.5px]">
              <DetailRow label="Created" value={formatDateTime(ticket.createdAt)} />
              <DetailRow label="Updated" value={formatDateTime(ticket.updatedAt)} />
              <DetailRow label="First response" value={detail.firstRespondedAt ? formatDateTime(detail.firstRespondedAt) : 'Not yet'} />
              {detail.messageId && (
                <div className="flex items-start justify-between gap-3">
                  <dt className="shrink-0 text-slate-400">Message ID</dt>
                  <dd className="truncate font-mono text-[9.5px] text-slate-500" title={detail.messageId}>
                    {detail.messageId}
                  </dd>
                </div>
              )}
              <div className="flex items-center justify-between gap-3 border-t border-line/70 pt-2.5">
                <dt className="text-slate-400">Ticket ID</dt>
                <dd className="flex items-center gap-1.5 font-mono text-[9.5px] text-slate-500">
                  {ticket.id.slice(0, 8)}…
                  <button
                    type="button"
                    onClick={copyId}
                    className="rounded p-0.5 text-slate-400 transition hover:bg-slate-100 hover:text-slate-600"
                    aria-label="Copy ticket ID"
                  >
                    <Copy className="h-2.5 w-2.5" />
                  </button>
                </dd>
              </div>
            </dl>
          </section>
        </aside>
      </div>
    </div>
  )
}

function PropertyRow({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex items-center justify-between gap-3 border-b border-line/60 py-1.5 last:border-0">
      <span className="text-[10.5px] text-slate-400">{label}</span>
      <div className="min-w-0">{children}</div>
    </div>
  )
}

function DetailRow({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex items-center justify-between gap-3">
      <dt className="text-slate-400">{label}</dt>
      <dd className="font-medium text-slate-600">{value}</dd>
    </div>
  )
}

function TriageCard({
  detail,
  canManage,
  pending,
  onRetriage,
  onUseDraft,
}: {
  detail: TicketDetail
  canManage: boolean
  pending: boolean
  onRetriage: () => void
  onUseDraft: (draft: string) => void
}) {
  const ai = detail.ai
  if (ai.triageStatus === 'PENDING') {
    return (
      <div className="ai-gradient-border rounded-2xl">
        <div className="ai-panel flex items-center gap-3 rounded-[15px] p-4">
          <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-gradient-to-br from-violet-500 to-indigo-500 text-white shadow-sm">
            <Sparkles className="h-4 w-4 animate-pulse" />
          </div>
          <div>
            <p className="text-[12px] font-semibold text-slate-800">DeskPilot AI is reading this conversation</p>
            <p className="text-[10.5px] text-slate-500">
              Retrieving knowledge, classifying intent, and drafting a grounded reply…
            </p>
          </div>
        </div>
      </div>
    )
  }
  if (ai.triageStatus === 'FAILED') {
    return (
      <div className="flex items-start gap-3 rounded-xl border border-rose-100 bg-rose-50/60 p-4">
        <AlertTriangle className="mt-0.5 h-4 w-4 text-rose-500" />
        <div className="flex-1">
          <p className="text-[12px] font-semibold text-rose-800">AI triage failed</p>
          <p className="text-[10.5px] text-rose-600">The ticket is routed to a human. You can safely re-run triage.</p>
        </div>
        {canManage && (
          <button
            type="button"
            onClick={onRetriage}
            disabled={pending}
            className="text-[11px] font-semibold text-rose-700 hover:underline"
          >
            Retry
          </button>
        )}
      </div>
    )
  }

  const confidence = ai.confidence ?? 0
  return (
    <div className="ai-gradient-border rounded-2xl">
      <div className={`ai-panel rounded-[15px] p-4 ${ai.triageStatus === 'NEEDS_REVIEW' ? 'shadow-[inset_0_0_0_1px_rgba(251,191,36,0.25)]' : ''}`}>
        <div className="flex flex-wrap items-center gap-2">
          <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-gradient-to-br from-violet-500 to-indigo-500 text-white shadow-sm shadow-violet-500/20">
            <Sparkles className="h-3.5 w-3.5" />
          </div>
          <span className="text-[12px] font-semibold text-slate-900">DeskPilot AI</span>
          <TriageBadge status={ai.triageStatus} confidence={ai.confidence} />
          <div className="ml-auto flex items-center gap-2">
            <ConfidenceRing value={confidence} />
            <span className="text-[10px] font-medium tabular-nums text-slate-400">confidence</span>
          </div>
        </div>

        {ai.triageStatus === 'NEEDS_REVIEW' && (
          <p className="mt-2.5 rounded-md bg-amber-50 px-2.5 py-1.5 text-[10.5px] leading-4 text-amber-800">
            Confidence is below the auto-route threshold. Review the summary and citations before sending.
          </p>
        )}

        <p className="mt-3 text-[12px] leading-[1.7] text-slate-600">{ai.summary}</p>

        {ai.suggestedReply && (
          <div className="mt-3 rounded-xl border border-violet-100/80 bg-white/80 px-3.5 py-3">
            <div className="flex items-center justify-between">
              <p className="flex items-center gap-1 text-[9px] font-semibold uppercase tracking-[0.14em] text-violet-500">
                <Sparkles className="h-2.5 w-2.5" />
                Suggested reply
              </p>
              {canManage && (
                <button
                  type="button"
                  onClick={() => onUseDraft(ai.suggestedReply ?? '')}
                  className="rounded-md bg-violet-50 px-2 py-1 text-[10px] font-semibold text-violet-700 transition hover:bg-violet-100"
                >
                  Use as reply
                </button>
              )}
            </div>
            <p className="prose-ticket mt-1.5 max-h-36 overflow-y-auto text-[11.5px] leading-[1.7] text-slate-600">
              {ai.suggestedReply}
            </p>
          </div>
        )}

        {ai.citations.length > 0 && (
          <div className="mt-3 flex flex-wrap items-center gap-1.5">
            <span className="text-[9px] font-semibold uppercase tracking-[0.12em] text-slate-400">Grounded in</span>
            {ai.citations.map((citation) => (
              <Link
                key={citation.articleId}
                to={`/knowledge?article=${citation.articleId}`}
                className="inline-flex items-center gap-1 rounded-full border border-line bg-white px-2 py-0.5 text-[9.5px] text-slate-500 transition hover:border-brand-200 hover:text-brand-700"
              >
                <BookOpen className="h-2.5 w-2.5" />
                {citation.title}
              </Link>
            ))}
          </div>
        )}
      </div>
    </div>
  )
}

function ConfidenceRing({ value }: { value: number }) {
  const size = 30
  const radius = 12
  const circumference = 2 * Math.PI * radius
  const offset = circumference - Math.max(0, Math.min(1, value)) * circumference
  const color = value >= 0.75 ? '#10b981' : '#f59e0b'
  return (
    <span className="relative inline-flex h-[30px] w-[30px] items-center justify-center">
      <svg viewBox={`0 0 ${size} ${size}`} className="absolute inset-0 h-full w-full -rotate-90">
        <circle cx={size / 2} cy={size / 2} r={radius} fill="none" stroke="#eef0f4" strokeWidth="3" />
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke={color}
          strokeWidth="3"
          strokeLinecap="round"
          strokeDasharray={circumference}
          strokeDashoffset={offset}
        />
      </svg>
      <span className="text-[8px] font-semibold tabular-nums text-slate-600">{Math.round(value * 100)}</span>
    </span>
  )
}

const AUTHOR_STYLES = {
  AGENT: { label: 'Agent', chip: 'bg-brand-50 text-brand-700', bubble: 'border-line bg-white' },
  CUSTOMER: { label: 'Customer', chip: 'bg-slate-100 text-slate-600', bubble: 'border-line bg-[#fafafb]' },
  AI: { label: 'AI', chip: 'bg-violet-50 text-violet-700', bubble: 'border-violet-100 bg-violet-50/40' },
  SYSTEM: { label: 'System', chip: 'bg-slate-100 text-slate-500', bubble: 'border-line bg-slate-50' },
} as const

function CommentBubble({ comment }: { comment: Comment }) {
  const style = AUTHOR_STYLES[comment.authorType]
  return (
    <article className="flex gap-3">
      <Avatar name={comment.authorName} />
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-2">
          <span className="text-[12.5px] font-semibold text-slate-900">{comment.authorName}</span>
          <span className={`rounded px-1.5 py-0.5 text-[9.5px] font-medium ${style.chip}`}>{style.label}</span>
          {comment.internal && (
            <span className="inline-flex items-center gap-1 rounded bg-amber-50 px-1.5 py-0.5 text-[9.5px] font-medium text-amber-800">
              <Lock className="h-2.5 w-2.5" />
              Internal note
            </span>
          )}
          <span className="text-[10px] text-slate-400">{formatDateTime(comment.createdAt)}</span>
        </div>
        <div
          className={`mt-2 rounded-2xl rounded-tl-md border px-4 py-3 ${
            comment.internal ? 'border-amber-200 bg-amber-50/40' : style.bubble
          }`}
        >
          <p className="prose-ticket text-[12px] leading-[1.75] text-slate-700">{comment.body}</p>
          {comment.citations.length > 0 && (
            <div className="mt-2 flex flex-wrap gap-1.5">
              {comment.citations.map((citation) => (
                <span
                  key={citation.articleId}
                  className="inline-flex items-center gap-1 rounded-full bg-white px-2 py-0.5 text-[9.5px] text-slate-500 ring-1 ring-line"
                >
                  <BookOpen className="h-2.5 w-2.5" />
                  {citation.title}
                </span>
              ))}
            </div>
          )}
        </div>
      </div>
    </article>
  )
}

function SlaTimer({
  label,
  dueAt,
  createdAt,
  metAt,
  breached,
  done,
}: {
  label: string
  dueAt: string | null
  createdAt: string
  metAt: string | null
  breached: boolean
  done: boolean
}) {
  const start = new Date(createdAt).getTime()
  const due = dueAt ? new Date(dueAt).getTime() : null
  const end = metAt ? new Date(metAt).getTime() : Date.now()
  const total = due ? Math.max(due - start, 1) : 1
  const elapsed = Math.min(Math.max(end - start, 0), total)
  const percent = done ? Math.round((elapsed / total) * 100) : Math.min(100, Math.round(((Date.now() - start) / total) * 100))
  const overdue = !done && due !== null && Date.now() > due

  return (
    <div>
      <div className="flex items-center justify-between text-[10.5px]">
        <span className="font-medium text-slate-600">{label}</span>
        {done ? (
          <span className={`inline-flex items-center gap-1 font-medium ${breached ? 'text-rose-600' : 'text-emerald-600'}`}>
            {breached ? <AlertTriangle className="h-2.5 w-2.5" /> : <CheckCircle2 className="h-2.5 w-2.5" />}
            {breached ? 'Breached' : 'Met'}
          </span>
        ) : overdue || breached ? (
          <span className="inline-flex items-center gap-1 font-semibold text-rose-600">
            <AlertTriangle className="h-2.5 w-2.5" />
            Overdue
          </span>
        ) : (
          <span className="text-[9.5px] text-slate-400">Due {dueAt ? formatDateTime(dueAt) : '—'}</span>
        )}
      </div>
      <div className="mt-1.5 h-1.5 overflow-hidden rounded-full bg-slate-100">
        <div
          className={`h-full rounded-full transition-all ${
            breached || overdue ? 'bg-rose-500' : done ? 'bg-emerald-500' : percent > 75 ? 'bg-amber-400' : 'bg-brand-500'
          }`}
          style={{ width: `${Math.min(100, Math.max(3, percent))}%` }}
        />
      </div>
      <div className="mt-1 flex justify-between text-[9px] text-slate-400">
        <span>{done && metAt ? `Responded ${timeAgo(metAt)}` : dueAt ? `${timeAgo(dueAt)}` : 'No policy'}</span>
        {done && breached && <span className="text-rose-400">First response missed</span>}
      </div>
    </div>
  )
}
