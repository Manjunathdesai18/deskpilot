import { useEffect, useState } from 'react'
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import {
  BarChart3,
  BookOpen,
  ChevronRight,
  ChevronsUpDown,
  Command,
  ExternalLink,
  FileText,
  Inbox,
  LogOut,
  Menu,
  Plus,
  Search,
  Settings,
  Sparkles,
  X,
} from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { useTicketStream } from '../lib/useTicketStream'
import { useToast } from './Toast'
import { Avatar, buttonPrimary, Spinner } from './ui'
import { NewTicketDialog } from './NewTicketDialog'
import { CommandPalette } from './CommandPalette'
import { humanize } from '../lib/format'

const PAGE_TITLES: Record<string, string> = {
  '/': 'Inbox',
  '/knowledge': 'Knowledge base',
  '/analytics': 'Analytics',
  '/audit': 'Audit log',
  '/settings': 'Settings',
}

function titleFor(pathname: string): string {
  if (PAGE_TITLES[pathname]) return PAGE_TITLES[pathname]
  if (pathname.startsWith('/tickets/')) return 'Conversation'
  return 'DeskPilot'
}

interface NavItem {
  to: string
  label: string
  icon: typeof Inbox
  badge?: number
}

export default function AppShell() {
  const { user, tenant, logout } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { toast } = useToast()
  const [mobileOpen, setMobileOpen] = useState(false)
  const [composeOpen, setComposeOpen] = useState(false)
  const [commandOpen, setCommandOpen] = useState(false)

  const { connected, online } = useTicketStream((event) => {
    queryClient.invalidateQueries({ queryKey: ['tickets'] })
    queryClient.invalidateQueries({ queryKey: ['analytics'] })
    if (event.type === 'ticket.created' && !event.replayed) {
      const data = event.data as { subject?: string; requesterName?: string }
      toast(
        `New ticket from ${data.requesterName ?? 'a customer'}${data.subject ? ` · ${data.subject}` : ''}`,
        'info',
      )
    }
    if (event.type === 'sla.breached' && !event.replayed) {
      toast('An SLA was breached. The ticket has been flagged.', 'error')
    }
    if (event.type === 'ticket.triage_failed' && !event.replayed) {
      toast('AI triage failed for a ticket. It has been routed for manual review.', 'error')
    }
    if (event.type === 'ticket.triaged') {
      queryClient.invalidateQueries({ queryKey: ['tickets'] })
    }
    const ticketId = (event.data as { ticketId?: string } | null)?.ticketId
    if (ticketId) {
      queryClient.invalidateQueries({ queryKey: ['ticket', ticketId] })
    }
  })

  const { data: analytics } = useQuery({
    queryKey: ['analytics', 'nav-badge'],
    queryFn: () => api.analytics(14),
    refetchInterval: 60_000,
  })

  useEffect(() => {
    setMobileOpen(false)
  }, [location.pathname])

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault()
        setCommandOpen((current) => !current)
      }
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'n') {
        event.preventDefault()
        setCommandOpen(false)
        setComposeOpen(true)
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [])

  if (!user || !tenant) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-canvas">
        <Spinner className="h-6 w-6" />
      </div>
    )
  }

  const workspaceItems: NavItem[] = [
    { to: '/', label: 'Inbox', icon: Inbox, badge: analytics?.activeTickets },
    { to: '/analytics', label: 'Analytics', icon: BarChart3 },
    { to: '/knowledge', label: 'Knowledge', icon: BookOpen },
  ]
  const operationsItems: NavItem[] = [
    ...(user.role === 'ADMIN' ? [{ to: '/audit', label: 'Audit log', icon: FileText }] : []),
    { to: '/settings', label: 'Settings', icon: Settings },
  ]

  const renderNavItem = (item: NavItem) => (
    <NavLink
      key={item.to}
      to={item.to}
      end={item.to === '/'}
      className={({ isActive }) =>
        `group flex items-center gap-2.5 rounded-lg px-2.5 py-[7px] text-[12.5px] font-medium transition ${
          isActive
            ? 'bg-white/[0.075] text-white shadow-[inset_0_1px_0_rgba(255,255,255,0.05)]'
            : 'text-white/45 hover:bg-white/[0.04] hover:text-white/85'
        }`
      }
    >
      {({ isActive }) => (
        <>
          <span
            className={`flex h-6 w-6 items-center justify-center rounded-md transition ${
              isActive ? 'bg-brand-500/15 text-brand-300' : 'text-white/35 group-hover:text-white/70'
            }`}
          >
            <item.icon className="h-[15px] w-[15px]" />
          </span>
          <span className="flex-1">{item.label}</span>
          {item.badge !== undefined && item.badge > 0 && (
            <span
              className={`rounded-full px-1.5 py-0.5 text-[9.5px] font-semibold tabular-nums ${
                isActive ? 'bg-white/10 text-white/70' : 'bg-white/[0.05] text-white/35'
              }`}
            >
              {item.badge}
            </span>
          )}
        </>
      )}
    </NavLink>
  )

  const sidebar = (
    <div className="relative flex h-full w-[264px] flex-col overflow-hidden bg-ink-950 text-white">
      <div className="pointer-events-none absolute -left-20 -top-24 h-64 w-64 rounded-full bg-brand-600/20 blur-[80px]" />
      <div className="pointer-events-none absolute -bottom-16 right-0 h-48 w-48 rounded-full bg-sky-500/10 blur-[70px]" />

      <div className="relative flex items-center justify-between px-4 pb-4 pt-5">
        <button type="button" onClick={() => navigate('/')} className="flex items-center gap-2.5 text-left">
          <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-indigo-400 via-brand-500 to-fuchsia-500 shadow-lg shadow-brand-600/30">
            <Sparkles className="h-[17px] w-[17px] text-white" />
          </span>
          <span>
            <span className="block text-[14px] font-semibold tracking-[-0.01em] text-white">DeskPilot</span>
            <span className="block text-[8.5px] font-medium uppercase tracking-[0.22em] text-white/30">
              Support OS
            </span>
          </span>
        </button>
        <button
          type="button"
          className="rounded-md p-1 text-white/40 hover:bg-white/5 hover:text-white lg:hidden"
          onClick={() => setMobileOpen(false)}
          aria-label="Close navigation"
        >
          <X className="h-4 w-4" />
        </button>
      </div>

      <div className="relative mx-3 mt-1">
        <button
          type="button"
          className="flex w-full items-center gap-2.5 rounded-xl border border-white/[0.07] bg-white/[0.03] px-2.5 py-2.5 text-left transition hover:border-white/10 hover:bg-white/[0.05]"
        >
          <span className="flex h-7 w-7 items-center justify-center rounded-lg bg-gradient-to-br from-indigo-300 to-sky-400 text-[11px] font-bold text-ink-950">
            {tenant.name.slice(0, 1)}
          </span>
          <span className="min-w-0 flex-1">
            <span className="block truncate text-[11.5px] font-semibold text-white/90">{tenant.name}</span>
            <span className="block truncate text-[9.5px] text-white/30">
              /{tenant.slug} · {humanize(tenant.plan)}
            </span>
          </span>
          <ChevronsUpDown className="h-3.5 w-3.5 text-white/25" />
        </button>
      </div>

      <nav className="relative flex-1 overflow-y-auto px-3 py-5">
        <p className="px-2.5 pb-2 text-[9px] font-semibold uppercase tracking-[0.18em] text-white/25">Workspace</p>
        <div className="space-y-0.5">{workspaceItems.map(renderNavItem)}</div>

        <p className="px-2.5 pb-2 pt-6 text-[9px] font-semibold uppercase tracking-[0.18em] text-white/25">
          Operations
        </p>
        <div className="space-y-0.5">{operationsItems.map(renderNavItem)}</div>

        <div className="mt-6 rounded-xl border border-white/[0.06] bg-white/[0.02] p-3">
          <div className="flex items-center gap-2">
            <span className="relative flex h-1.5 w-1.5">
              <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-emerald-400 opacity-60" />
              <span className="relative inline-flex h-1.5 w-1.5 rounded-full bg-emerald-400" />
            </span>
            <span className="text-[10.5px] font-medium text-white/70">AI triage active</span>
            <span className="ml-auto rounded bg-white/[0.06] px-1.5 py-0.5 text-[8px] font-semibold uppercase tracking-[0.12em] text-white/30">
              Auto
            </span>
          </div>
          <p className="mt-2 text-[10px] leading-[1.6] text-white/30">
            Grounded in your knowledge base. Low-confidence results route to human review.
          </p>
          <div className="mt-2.5 h-1 overflow-hidden rounded-full bg-white/[0.06]">
            <div className="h-full w-[75%] rounded-full bg-gradient-to-r from-brand-500 via-violet-400 to-sky-400" />
          </div>
          <p className="mt-1.5 text-[9px] text-white/25">75% confidence guardrail</p>
        </div>
      </nav>

      <div className="relative border-t border-white/[0.06] px-3 py-3">
        <div className="flex items-center gap-2.5">
          <Avatar name={user.name} size="sm" />
          <button
            type="button"
            onClick={() => navigate('/settings')}
            className="min-w-0 flex-1 text-left"
          >
            <span className="block truncate text-[11.5px] font-semibold text-white/85">{user.name}</span>
            <span className="block truncate text-[9px] uppercase tracking-[0.12em] text-white/30">{user.role}</span>
          </button>
          <button
            type="button"
            onClick={() => void logout()}
            aria-label="Sign out"
            title="Sign out"
            className="rounded-md p-1.5 text-white/30 transition hover:bg-white/5 hover:text-white/80"
          >
            <LogOut className="h-3.5 w-3.5" />
          </button>
        </div>
      </div>
    </div>
  )

  return (
    <div className="min-h-screen bg-canvas">
      <aside className="fixed inset-y-0 left-0 z-40 hidden lg:block">{sidebar}</aside>

      {mobileOpen && (
        <div className="fixed inset-0 z-50 lg:hidden">
          <button
            type="button"
            aria-label="Close navigation"
            className="absolute inset-0 bg-slate-950/60 backdrop-blur-[2px]"
            onClick={() => setMobileOpen(false)}
          />
          <div className="animate-fade-in absolute inset-y-0 left-0 shadow-2xl">{sidebar}</div>
        </div>
      )}

      <div className="flex min-h-screen w-full flex-col lg:pl-[264px]">
        <header className="sticky top-0 z-30 flex h-16 items-center gap-3 border-b border-line/80 bg-white/80 px-4 backdrop-blur-xl sm:px-6">
          <button
            type="button"
            onClick={() => setMobileOpen(true)}
            className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 lg:hidden"
            aria-label="Open navigation"
          >
            <Menu className="h-5 w-5" />
          </button>

          <div className="flex min-w-0 items-center gap-1.5 text-[12px]">
            <span className="hidden truncate text-slate-400 sm:inline">{tenant.name}</span>
            <ChevronRight className="hidden h-3 w-3 shrink-0 text-slate-300 sm:inline" />
            <span className="truncate font-medium text-slate-800">{titleFor(location.pathname)}</span>
          </div>

          <div className="ml-auto flex items-center gap-2">
            <button
              type="button"
              onClick={() => setCommandOpen(true)}
              className="hidden h-8 items-center gap-2 rounded-lg border border-line bg-white px-2.5 text-[11.5px] text-slate-400 shadow-[0_1px_2px_rgba(9,9,11,0.03)] transition hover:border-slate-300 hover:text-slate-600 md:flex"
            >
              <Search className="h-3.5 w-3.5" />
              <span className="w-[96px] text-left">Search…</span>
              <span className="flex items-center gap-0.5 rounded border border-line bg-slate-50 px-1 py-0.5 text-[9px] font-medium text-slate-400">
                <Command className="h-2.5 w-2.5" />K
              </span>
            </button>

            <span
              className={`hidden items-center gap-1.5 rounded-full border px-2.5 py-1 text-[10.5px] font-medium sm:inline-flex ${
                connected
                  ? 'border-emerald-200/80 bg-emerald-50/80 text-emerald-700'
                  : 'border-amber-200/80 bg-amber-50/80 text-amber-700'
              }`}
              title={connected ? 'Live updates connected' : 'Reconnecting to the live stream'}
            >
              <span className={`h-1.5 w-1.5 rounded-full ${connected ? 'live-dot bg-emerald-500' : 'bg-amber-500'}`} />
              {connected ? 'Live' : 'Reconnecting'}
              {connected && online > 0 && (
                <span className="text-emerald-600/70">
                  · {online} <span className="hidden xl:inline">online</span>
                </span>
              )}
            </span>

            <a
              href="/swagger-ui.html"
              target="_blank"
              rel="noreferrer"
              className="hidden h-8 items-center gap-1.5 rounded-lg px-2 text-[11.5px] font-medium text-slate-400 transition hover:bg-slate-100 hover:text-slate-700 xl:inline-flex"
              title="Open API documentation"
            >
              API
              <ExternalLink className="h-3 w-3" />
            </a>

            <button type="button" className={buttonPrimary} onClick={() => setComposeOpen(true)}>
              <Plus className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">New ticket</span>
            </button>
          </div>
        </header>

        <main className="flex-1">
          <Outlet />
        </main>
      </div>

      <NewTicketDialog open={composeOpen} onClose={() => setComposeOpen(false)} />
      <CommandPalette
        open={commandOpen}
        onClose={() => setCommandOpen(false)}
        onCompose={() => {
          setCommandOpen(false)
          setComposeOpen(true)
        }}
      />
    </div>
  )
}
