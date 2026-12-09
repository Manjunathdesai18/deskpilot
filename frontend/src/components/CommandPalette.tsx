import { useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  ArrowUpRight,
  BarChart3,
  BookOpen,
  CornerDownLeft,
  FileText,
  Inbox,
  Plus,
  Search,
  Settings,
  Sparkles,
} from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { humanize, timeAgo } from '../lib/format'
import type { TicketSummary } from '../lib/types'

interface Command {
  id: string
  label: string
  hint?: string
  icon: typeof Inbox
  run: () => void
}

export function CommandPalette({
  open,
  onClose,
  onCompose,
}: {
  open: boolean
  onClose: () => void
  onCompose: () => void
}) {
  const navigate = useNavigate()
  const { user } = useAuth()
  const inputRef = useRef<HTMLInputElement>(null)
  const [term, setTerm] = useState('')
  const [active, setActive] = useState(0)

  useEffect(() => {
    if (!open) return
    setTerm('')
    setActive(0)
    window.setTimeout(() => inputRef.current?.focus(), 30)
  }, [open])

  const ticketsQuery = useQuery({
    queryKey: ['command', 'tickets', term.trim()],
    queryFn: () => api.listTickets({ q: term.trim() || undefined, limit: 6 }),
    enabled: open,
    staleTime: 10_000,
  })

  const commands = useMemo<Command[]>(() => {
    const go = (path: string) => () => {
      navigate(path)
      onClose()
    }
    return [
      { id: 'compose', label: 'Create a new ticket', hint: 'Compose', icon: Plus, run: onCompose },
      { id: 'inbox', label: 'Go to Inbox', hint: 'Workspace', icon: Inbox, run: go('/') },
      { id: 'analytics', label: 'Go to Analytics', hint: 'Workspace', icon: BarChart3, run: go('/analytics') },
      { id: 'knowledge', label: 'Go to Knowledge base', hint: 'Workspace', icon: BookOpen, run: go('/knowledge') },
      ...(user?.role === 'ADMIN'
        ? [{ id: 'audit', label: 'Go to Audit log', hint: 'Operations', icon: FileText, run: go('/audit') }]
        : []),
      { id: 'settings', label: 'Go to Settings', hint: 'Operations', icon: Settings, run: go('/settings') },
    ]
  }, [navigate, onClose, onCompose, user?.role])

  const lowered = term.trim().toLowerCase()
  const filteredCommands = lowered
    ? commands.filter((command) => command.label.toLowerCase().includes(lowered))
    : commands
  const tickets = lowered ? (ticketsQuery.data?.items ?? []) : (ticketsQuery.data?.items ?? [])
  const rows: Array<{ type: 'command'; command: Command } | { type: 'ticket'; ticket: TicketSummary }> = [
    ...filteredCommands.map((command) => ({ type: 'command' as const, command })),
    ...tickets.map((ticket) => ({ type: 'ticket' as const, ticket })),
  ]

  useEffect(() => {
    setActive(0)
  }, [term])

  useEffect(() => {
    if (!open) return
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault()
        onClose()
      }
      if (event.key === 'ArrowDown') {
        event.preventDefault()
        setActive((current) => Math.min(current + 1, Math.max(rows.length - 1, 0)))
      }
      if (event.key === 'ArrowUp') {
        event.preventDefault()
        setActive((current) => Math.max(current - 1, 0))
      }
      if (event.key === 'Enter') {
        const row = rows[active]
        if (!row) return
        event.preventDefault()
        if (row.type === 'command') row.command.run()
        else {
          navigate(`/tickets/${row.ticket.id}`)
          onClose()
        }
      }
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [active, navigate, onClose, open, rows])

  if (!open) return null

  const showTicketHeading = tickets.length > 0
  let commandIndex = -1

  return (
    <div className="fixed inset-0 z-[70] flex items-start justify-center bg-slate-950/50 px-4 pt-[12vh] backdrop-blur-[3px]">
      <button type="button" aria-label="Close command palette" className="absolute inset-0 cursor-default" onClick={onClose} />
      <div className="animate-scale-in relative z-10 w-full max-w-[580px] overflow-hidden rounded-2xl border border-white/[0.08] bg-[#101014] text-white shadow-float">
        <div className="flex items-center gap-3 border-b border-white/[0.07] px-4">
          <Search className="h-4 w-4 shrink-0 text-white/30" />
          <input
            ref={inputRef}
            value={term}
            onChange={(event) => setTerm(event.target.value)}
            placeholder="Search tickets, jump to a page, or create…"
            className="h-14 w-full bg-transparent text-[14px] text-white outline-none placeholder:text-white/30"
          />
          <kbd className="shrink-0 rounded border border-white/10 bg-white/[0.04] px-1.5 py-0.5 text-[9.5px] text-white/30">ESC</kbd>
        </div>

        <div className="max-h-[52vh] overflow-y-auto p-2">
          {rows.length === 0 ? (
            <div className="px-4 py-12 text-center">
              <Sparkles className="mx-auto h-5 w-5 text-white/20" />
              <p className="mt-3 text-[13px] text-white/60">No matches for “{term}”</p>
              <p className="mt-1 text-[11.5px] text-white/30">Try a ticket subject, requester, or a page name.</p>
            </div>
          ) : (
            <>
              {filteredCommands.length > 0 && (
                <p className="px-2.5 pb-1.5 pt-2 text-[9.5px] font-semibold uppercase tracking-[0.16em] text-white/25">
                  {lowered ? 'Actions' : 'Quick actions'}
                </p>
              )}
              {filteredCommands.map((command) => {
                commandIndex += 1
                const index = commandIndex
                return (
                  <button
                    key={command.id}
                    type="button"
                    onMouseEnter={() => setActive(index)}
                    onClick={command.run}
                    className={`flex w-full items-center gap-3 rounded-lg px-2.5 py-2.5 text-left transition ${
                      active === index ? 'bg-white/[0.07]' : 'hover:bg-white/[0.04]'
                    }`}
                  >
                    <span className="flex h-7 w-7 items-center justify-center rounded-md border border-white/[0.07] bg-white/[0.03] text-white/50">
                      <command.icon className="h-3.5 w-3.5" />
                    </span>
                    <span className="flex-1 text-[12.5px] font-medium text-white/85">{command.label}</span>
                    <span className="text-[10px] uppercase tracking-wider text-white/25">{command.hint}</span>
                    <ArrowUpRight className="h-3 w-3 text-white/20" />
                  </button>
                )
              })}

              {showTicketHeading && (
                <p className="px-2.5 pb-1.5 pt-4 text-[9.5px] font-semibold uppercase tracking-[0.16em] text-white/25">
                  {lowered ? 'Conversations' : 'Recent conversations'}
                </p>
              )}
              {tickets.map((ticket) => {
                commandIndex += 1
                const index = commandIndex
                return (
                  <button
                    key={ticket.id}
                    type="button"
                    onMouseEnter={() => setActive(index)}
                    onClick={() => {
                      navigate(`/tickets/${ticket.id}`)
                      onClose()
                    }}
                    className={`flex w-full items-center gap-3 rounded-lg px-2.5 py-2 text-left transition ${
                      active === index ? 'bg-white/[0.07]' : 'hover:bg-white/[0.04]'
                    }`}
                  >
                    <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-md border border-white/[0.07] bg-white/[0.03] text-[9.5px] font-semibold uppercase text-white/40">
                      {ticket.requesterName.slice(0, 2)}
                    </span>
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-[12.5px] font-medium text-white/85">{ticket.subject}</span>
                      <span className="block truncate text-[10.5px] text-white/35">
                        {ticket.requesterName} · {humanize(ticket.status)} · {timeAgo(ticket.updatedAt)}
                      </span>
                    </span>
                    <span
                      className={`h-1.5 w-1.5 shrink-0 rounded-full ${
                        ticket.priority === 'URGENT'
                          ? 'bg-rose-400'
                          : ticket.priority === 'HIGH'
                            ? 'bg-amber-400'
                            : ticket.priority === 'NORMAL'
                              ? 'bg-sky-400'
                              : 'bg-white/25'
                      }`}
                    />
                  </button>
                )
              })}
            </>
          )}
        </div>

        <div className="flex items-center gap-3 border-t border-white/[0.07] px-4 py-2.5 text-[10px] text-white/30">
          <span className="flex items-center gap-1">
            <kbd className="rounded border border-white/10 px-1 py-0.5 text-[9px]">↑</kbd>
            <kbd className="rounded border border-white/10 px-1 py-0.5 text-[9px]">↓</kbd>
            navigate
          </span>
          <span className="flex items-center gap-1">
            <CornerDownLeft className="h-3 w-3" />
            open
          </span>
          <span className="ml-auto flex items-center gap-1.5">
            <Sparkles className="h-3 w-3 text-brand-400" />
            DeskPilot command bar
          </span>
        </div>
      </div>
    </div>
  )
}
