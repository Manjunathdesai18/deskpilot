import { useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Building2,
  Check,
  Copy,
  KeyRound,
  Loader2,
  Lock,
  Plus,
  Settings2,
  ShieldCheck,
  Sparkles,
  TimerReset,
  Trash2,
  UserPlus,
  Users,
} from 'lucide-react'
import { api } from '../lib/api'
import { useAuth } from '../lib/auth'
import { formatDate, formatDateTime, formatMinutes, humanize } from '../lib/format'
import type { CreatedApiKey, Role } from '../lib/types'
import {
  Avatar,
  ErrorState,
  Field,
  LoadingBlock,
  Modal,
  buttonPrimary,
  buttonSecondary,
  inputClass,
} from '../components/ui'
import { useToast } from '../components/Toast'

type Tab = 'workspace' | 'team' | 'api-keys' | 'security' | 'sla'

const TABS: { id: Tab; label: string; icon: typeof Building2; adminOnly?: boolean }[] = [
  { id: 'workspace', label: 'Workspace', icon: Building2 },
  { id: 'team', label: 'Team', icon: Users },
  { id: 'api-keys', label: 'API keys', icon: KeyRound },
  { id: 'security', label: 'Security', icon: ShieldCheck },
  { id: 'sla', label: 'SLA policies', icon: TimerReset },
]

const TIMEZONES = [
  'UTC',
  'Asia/Kolkata',
  'Asia/Singapore',
  'Asia/Tokyo',
  'Europe/London',
  'Europe/Berlin',
  'Europe/Paris',
  'America/New_York',
  'America/Chicago',
  'America/Denver',
  'America/Los_Angeles',
  'Australia/Sydney',
]

export default function SettingsPage() {
  const { user } = useAuth()
  const [tab, setTab] = useState<Tab>('workspace')
  const isAdmin = user?.role === 'ADMIN'

  return (
    <div className="mx-auto w-full max-w-[1360px] px-4 pb-16 pt-7 sm:px-6 lg:px-8">
      <div>
        <div className="flex items-center gap-2">
          <span className="flex h-5 w-5 items-center justify-center rounded-md border border-line bg-white shadow-sm">
            <Settings2 className="h-3 w-3 text-slate-500" />
          </span>
          <p className="text-[9.5px] font-semibold uppercase tracking-[0.18em] text-slate-400">Workspace controls</p>
        </div>
        <h2 className="mt-2 text-[29px] font-semibold leading-tight tracking-[-0.03em] text-slate-900">Settings</h2>
        <p className="mt-1.5 max-w-2xl text-[12.5px] leading-5 text-slate-500">
          Manage the workspace, teammates, machine credentials, two-factor authentication, and SLA targets.
        </p>
      </div>

      <div className="mt-6 flex flex-col gap-5 lg:flex-row">
        <nav className="no-scrollbar flex gap-1 overflow-x-auto rounded-2xl border border-line bg-white p-1.5 shadow-card lg:w-56 lg:shrink-0 lg:flex-col lg:self-start">
          {TABS.map((item) => (
            <button
              key={item.id}
              type="button"
              onClick={() => setTab(item.id)}
              className={`flex shrink-0 items-center gap-2.5 rounded-lg px-3 py-2 text-[11.5px] font-medium transition ${
                tab === item.id
                  ? 'bg-ink-950 text-white shadow-[0_1px_2px_rgba(9,9,11,0.15)]'
                  : 'text-slate-500 hover:bg-slate-50 hover:text-slate-800'
              }`}
            >
              <item.icon className={`h-3.5 w-3.5 ${tab === item.id ? 'text-white/60' : 'text-slate-400'}`} />
              {item.label}
              {item.adminOnly && !isAdmin && <Lock className="ml-auto h-3 w-3 opacity-50" />}
            </button>
          ))}
        </nav>

        <div className="min-w-0 flex-1">
          {tab === 'workspace' && <WorkspaceTab />}
          {tab === 'team' && <TeamTab />}
          {tab === 'api-keys' && <ApiKeysTab />}
          {tab === 'security' && <SecurityTab />}
          {tab === 'sla' && <SlaTab />}
        </div>
      </div>
    </div>
  )
}

function WorkspaceTab() {
  const { tenant, user, reloadIdentity } = useAuth()
  const { toast } = useToast()
  const [name, setName] = useState(tenant?.name ?? '')
  const [timezone, setTimezone] = useState(tenant?.timezone ?? 'UTC')
  const canEdit = user?.role === 'ADMIN'

  const usersQuery = useQuery({ queryKey: ['users'], queryFn: api.listUsers })
  const slaQuery = useQuery({ queryKey: ['sla-policies'], queryFn: api.listSlaPolicies })

  useEffect(() => {
    setName(tenant?.name ?? '')
    setTimezone(tenant?.timezone ?? 'UTC')
  }, [tenant?.name, tenant?.timezone])

  const mutation = useMutation({
    mutationFn: () => api.updateTenant({ name, timezone }),
    onSuccess: async () => {
      await reloadIdentity()
      toast('Workspace settings saved.')
    },
    onError: (error: Error) => toast(error.message, 'error'),
  })

  return (
    <div className="grid gap-5 xl:grid-cols-[minmax(0,1fr)_264px]">
      <Card title="Workspace profile" description="Identity and the timezone used by business-hours SLA calculations.">
        <form
          onSubmit={(event) => {
            event.preventDefault()
            mutation.mutate()
          }}
          className="max-w-xl space-y-4"
        >
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Workspace name">
              <input
                className={inputClass}
                value={name}
                onChange={(event) => setName(event.target.value)}
                disabled={!canEdit || mutation.isPending}
                required
                maxLength={120}
              />
            </Field>
            <Field label="Slug" hint="immutable">
              <input className={`${inputClass} bg-slate-50 text-slate-500`} value={tenant?.slug ?? ''} readOnly />
            </Field>
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Business-hours timezone">
              <select
                className={inputClass}
                value={timezone}
                onChange={(event) => setTimezone(event.target.value)}
                disabled={!canEdit || mutation.isPending}
              >
                {TIMEZONES.map((zone) => (
                  <option key={zone} value={zone}>
                    {zone}
                  </option>
                ))}
              </select>
            </Field>
            <Field label="Plan">
              <input className={`${inputClass} bg-slate-50 capitalize text-slate-500`} value={tenant?.plan ?? ''} readOnly />
            </Field>
          </div>
          {canEdit && (
            <div className="flex justify-end border-t border-line pt-4">
              <button type="submit" className={buttonPrimary} disabled={mutation.isPending || !name.trim()}>
                {mutation.isPending && <Loader2 className="h-4 w-4 animate-spin" />}
                Save workspace
              </button>
            </div>
          )}
          {!canEdit && <p className="text-[11.5px] text-slate-400">Only workspace admins can change these settings.</p>}
        </form>
      </Card>

      <aside className="space-y-4">
        <section className="rounded-2xl border border-line bg-white p-5 shadow-card">
          <p className="text-[9.5px] font-semibold uppercase tracking-[0.16em] text-slate-400">At a glance</p>
          <dl className="mt-4 space-y-3.5">
            {[
              { label: 'Plan', value: tenant?.plan ? <span className="capitalize">{tenant.plan}</span> : '—' },
              { label: 'Teammates', value: usersQuery.data ? `${usersQuery.data.length} members` : '—' },
              { label: 'SLA policies', value: slaQuery.data ? `${slaQuery.data.length} targets` : '—' },
              { label: 'Business hours', value: timezone.split('/').pop()?.replace('_', ' ') ?? timezone },
            ].map((row) => (
              <div key={row.label} className="flex items-center justify-between gap-3 border-b border-line/70 pb-3 last:border-0 last:pb-0">
                <dt className="text-[11px] text-slate-500">{row.label}</dt>
                <dd className="text-[11.5px] font-medium tabular-nums text-slate-800">{row.value}</dd>
              </div>
            ))}
          </dl>
        </section>

        <section className="rounded-2xl border border-brand-100 bg-gradient-to-br from-brand-50/90 to-white p-5 shadow-card">
          <p className="flex items-center gap-1.5 text-[10px] font-semibold uppercase tracking-[0.14em] text-brand-600">
            <Sparkles className="h-3 w-3" />
            Demo workspace
          </p>
          <p className="mt-2 text-[11.5px] leading-5 text-slate-600">
            Seeded with 55 conversations, 10 knowledge articles, and four SLA targets. Every change stays inside this
            tenant and is written to the audit log.
          </p>
        </section>
      </aside>
    </div>
  )
}

function TeamTab() {
  const { user } = useAuth()
  const { toast } = useToast()
  const queryClient = useQueryClient()
  const [inviteOpen, setInviteOpen] = useState(false)
  const canManage = user?.role === 'ADMIN'

  const query = useQuery({ queryKey: ['users'], queryFn: api.listUsers })

  const updateMutation = useMutation({
    mutationFn: ({ id, role, active }: { id: string; role?: Role; active?: boolean }) => api.updateUser(id, { role, active }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['users'] })
      toast('Teammate updated.')
    },
    onError: (error: Error) => toast(error.message, 'error'),
  })

  return (
    <Card
      title="Team"
      description="Roles map to API capabilities. Viewers can read but never mutate tickets."
      action={
        canManage ? (
          <button type="button" className={buttonPrimary} onClick={() => setInviteOpen(true)}>
            <UserPlus className="h-4 w-4" />
            Invite
          </button>
        ) : undefined
      }
    >
      {query.isPending ? (
        <LoadingBlock label="Loading teammates" />
      ) : query.isError ? (
        <ErrorState message="The team directory could not be loaded." onRetry={() => void query.refetch()} />
      ) : (
        <div className="-mx-5 overflow-x-auto">
          <table className="w-full min-w-[600px] text-left">
            <thead>
              <tr className="border-b border-line bg-[#fafafb] text-[9px] uppercase tracking-[0.12em] text-slate-400">
                <th className="px-5 py-2.5 font-semibold">Teammate</th>
                <th className="px-3 py-2.5 font-semibold">Role</th>
                <th className="px-3 py-2.5 font-semibold">2FA</th>
                <th className="px-3 py-2.5 font-semibold">Joined</th>
                <th className="px-5 py-2.5 text-right font-semibold">Access</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-line/70">
              {(query.data ?? []).map((member) => {
                const isSelf = member.id === user?.id
                return (
                  <tr key={member.id} className="text-[12px]">
                    <td className="px-5 py-3">
                      <div className="flex items-center gap-2.5">
                        <Avatar name={member.name} size="sm" />
                        <div className="min-w-0">
                          <p className="truncate font-medium text-slate-800">
                            {member.name} {isSelf && <span className="text-[10px] text-slate-400">(you)</span>}
                          </p>
                          <p className="truncate text-[10.5px] text-slate-400">{member.email}</p>
                        </div>
                      </div>
                    </td>
                    <td className="px-3 py-3">
                      {canManage && !isSelf ? (
                        <select
                          value={member.role}
                          onChange={(event) => updateMutation.mutate({ id: member.id, role: event.target.value as Role })}
                          className="cursor-pointer rounded-md border border-line bg-white px-2 py-1 text-[11px] text-slate-600 outline-none transition hover:border-slate-300 focus:border-brand-400"
                        >
                          <option value="ADMIN">Admin</option>
                          <option value="AGENT">Agent</option>
                          <option value="VIEWER">Viewer</option>
                        </select>
                      ) : (
                        <span className="rounded-md bg-slate-100 px-1.5 py-0.5 text-[10.5px] font-medium text-slate-600">
                          {member.role}
                        </span>
                      )}
                    </td>
                    <td className="px-3 py-3">
                      <span className={`inline-flex items-center gap-1 text-[10.5px] ${member.totpEnabled ? 'text-emerald-600' : 'text-slate-400'}`}>
                        <ShieldCheck className="h-3 w-3" />
                        {member.totpEnabled ? 'Enabled' : 'Off'}
                      </span>
                    </td>
                    <td className="px-3 py-3 text-[10.5px] text-slate-400">{formatDate(member.createdAt)}</td>
                    <td className="px-5 py-3 text-right">
                      {canManage && !isSelf ? (
                        <button
                          type="button"
                          onClick={() => updateMutation.mutate({ id: member.id, active: !member.active })}
                          className={`rounded-md px-2 py-1 text-[10.5px] font-semibold transition ${
                            member.active
                              ? 'text-rose-600 hover:bg-rose-50'
                              : 'text-emerald-600 hover:bg-emerald-50'
                          }`}
                        >
                          {member.active ? 'Deactivate' : 'Reactivate'}
                        </button>
                      ) : (
                        <span className="text-[10.5px] text-slate-400">{member.active ? 'Active' : 'Inactive'}</span>
                      )}
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}

      <InviteDialog
        open={inviteOpen}
        onClose={() => setInviteOpen(false)}
        onInvited={() => {
          queryClient.invalidateQueries({ queryKey: ['users'] })
          setInviteOpen(false)
          toast('Teammate invited with a temporary password.')
        }}
      />
    </Card>
  )
}

function InviteDialog({ open, onClose, onInvited }: { open: boolean; onClose: () => void; onInvited: () => void }) {
  const { toast } = useToast()
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [role, setRole] = useState<Role>('AGENT')
  const [password, setPassword] = useState('')

  const mutation = useMutation({
    mutationFn: () => api.inviteUser({ name, email, role, temporaryPassword: password }),
    onSuccess: () => {
      setName('')
      setEmail('')
      setPassword('')
      setRole('AGENT')
      onInvited()
    },
    onError: (error: Error) => toast(error.message, 'error'),
  })

  function generate() {
    const alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$'
    const random = Array.from({ length: 14 }, () => alphabet[Math.floor(Math.random() * alphabet.length)]).join('')
    setPassword(`Dp!${random}`)
  }

  return (
    <Modal open={open} title="Invite a teammate" description="They sign in immediately with the temporary password." onClose={onClose}>
      <form
        className="space-y-4"
        onSubmit={(event: FormEvent) => {
          event.preventDefault()
          mutation.mutate()
        }}
      >
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Full name">
            <input className={inputClass} required value={name} onChange={(event) => setName(event.target.value)} />
          </Field>
          <Field label="Work email">
            <input
              className={inputClass}
              type="email"
              required
              value={email}
              onChange={(event) => setEmail(event.target.value)}
            />
          </Field>
        </div>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Role">
            <select className={inputClass} value={role} onChange={(event) => setRole(event.target.value as Role)}>
              <option value="AGENT">Agent</option>
              <option value="VIEWER">Viewer</option>
              <option value="ADMIN">Admin</option>
            </select>
          </Field>
          <Field label="Temporary password" hint="min 8 characters">
            <div className="flex gap-2">
              <input
                className={inputClass}
                required
                minLength={8}
                value={password}
                onChange={(event) => setPassword(event.target.value)}
                placeholder="Generate or type"
              />
              <button type="button" className={buttonSecondary} onClick={generate}>
                Generate
              </button>
            </div>
          </Field>
        </div>
        <div className="flex justify-end gap-2 border-t border-line pt-4">
          <button type="button" className={buttonSecondary} onClick={onClose}>
            Cancel
          </button>
          <button type="submit" className={buttonPrimary} disabled={mutation.isPending}>
            {mutation.isPending && <Loader2 className="h-4 w-4 animate-spin" />}
            Send invite
          </button>
        </div>
      </form>
    </Modal>
  )
}

const SCOPES = [
  { id: 'tickets:read', label: 'Read tickets' },
  { id: 'tickets:write', label: 'Write tickets' },
  { id: 'knowledge:read', label: 'Read knowledge' },
  { id: 'analytics:read', label: 'Read analytics' },
  { id: 'admin', label: 'Admin' },
]

function ApiKeysTab() {
  const { user } = useAuth()
  const { toast } = useToast()
  const queryClient = useQueryClient()
  const [name, setName] = useState('')
  const [scopes, setScopes] = useState<string[]>(['tickets:read'])
  const [created, setCreated] = useState<CreatedApiKey | null>(null)
  const [revealed, setRevealed] = useState(false)
  const isAdmin = user?.role === 'ADMIN'

  const query = useQuery({ queryKey: ['api-keys'], queryFn: api.listApiKeys, enabled: isAdmin })

  const createMutation = useMutation({
    mutationFn: () => api.createApiKey(name, scopes),
    onSuccess: (key) => {
      setCreated(key)
      setRevealed(false)
      setName('')
      queryClient.invalidateQueries({ queryKey: ['api-keys'] })
      toast('API key created. Copy it now — it is shown once.')
    },
    onError: (error: Error) => toast(error.message, 'error'),
  })

  const revokeMutation = useMutation({
    mutationFn: (id: string) => api.revokeApiKey(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['api-keys'] })
      toast('API key revoked.')
    },
    onError: (error: Error) => toast(error.message, 'error'),
  })

  if (!isAdmin) {
    return (
      <Card title="API keys" description="Machine credentials are restricted to workspace admins.">
        <div className="rounded-xl border border-dashed border-slate-200 bg-slate-50/50 px-4 py-10 text-center">
          <Lock className="mx-auto h-5 w-5 text-slate-400" />
          <p className="mt-2 text-[12.5px] text-slate-500">You need the ADMIN role to manage API keys.</p>
        </div>
      </Card>
    )
  }

  return (
    <div className="space-y-5">
      <Card
        title="Create an API key"
        description="Keys are hashed at rest and can be scoped to the minimum capability your integration needs."
      >
        <form
          className="space-y-4"
          onSubmit={(event) => {
            event.preventDefault()
            createMutation.mutate()
          }}
        >
          <div className="grid gap-4 sm:grid-cols-[1fr_1.4fr]">
            <Field label="Key name">
              <input
                className={inputClass}
                required
                maxLength={80}
                value={name}
                onChange={(event) => setName(event.target.value)}
                placeholder="CI smoke tests"
              />
            </Field>
            <Field label="Scopes">
              <div className="flex flex-wrap gap-1.5 pt-1">
                {SCOPES.map((scope) => {
                  const checked = scopes.includes(scope.id)
                  return (
                    <button
                      key={scope.id}
                      type="button"
                      onClick={() =>
                        setScopes((current) =>
                          checked ? current.filter((item) => item !== scope.id) : [...current, scope.id],
                        )
                      }
                      className={`rounded-md px-2 py-1 text-[10.5px] font-medium transition ${
                        checked ? 'bg-ink-950 text-white' : 'bg-slate-100 text-slate-500 hover:bg-slate-200'
                      }`}
                    >
                      {scope.label}
                    </button>
                  )
                })}
              </div>
            </Field>
          </div>
          <div className="flex justify-end">
            <button type="submit" className={buttonPrimary} disabled={createMutation.isPending || scopes.length === 0 || !name.trim()}>
              {createMutation.isPending ? <Loader2 className="h-4 w-4 animate-spin" /> : <Plus className="h-4 w-4" />}
              Create key
            </button>
          </div>
        </form>

        {created && (
          <div className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50/70 p-4">
            <div className="flex items-start gap-2">
              <KeyRound className="mt-0.5 h-4 w-4 text-emerald-600" />
              <div className="min-w-0 flex-1">
                <p className="text-[12px] font-semibold text-emerald-800">Copy “{created.name}” now</p>
                <p className="text-[11px] text-emerald-700/80">This is the only time the raw key will be displayed.</p>
                <div className="mt-2 flex flex-wrap items-center gap-2">
                  <code className="min-w-0 flex-1 overflow-x-auto rounded-md bg-white px-2.5 py-1.5 font-mono text-[11px] text-slate-700 ring-1 ring-emerald-200">
                    {revealed ? created.key : `${created.key.slice(0, 10)}${'•'.repeat(28)}`}
                  </code>
                  <button type="button" className={buttonSecondary} onClick={() => setRevealed((value) => !value)}>
                    {revealed ? 'Hide' : 'Reveal'}
                  </button>
                  <button
                    type="button"
                    className={buttonSecondary}
                    onClick={() =>
                      void navigator.clipboard?.writeText(created.key).then(() => toast('API key copied.'))
                    }
                  >
                    <Copy className="h-3.5 w-3.5" />
                    Copy
                  </button>
                  <button type="button" className={buttonSecondary} onClick={() => setCreated(null)}>
                    Done
                  </button>
                </div>
              </div>
            </div>
          </div>
        )}
      </Card>

      <Card title="Active keys" description="Revoking a key takes effect on the next request.">
        {query.isPending ? (
          <LoadingBlock label="Loading API keys" />
        ) : (query.data ?? []).length === 0 ? (
          <p className="py-6 text-center text-[12px] text-slate-400">No API keys yet. Create one for your first integration.</p>
        ) : (
          <div className="-mx-5 overflow-x-auto">
            <table className="w-full min-w-[560px] text-left">
              <thead>
                <tr className="border-b border-line bg-[#fafafb] text-[9px] uppercase tracking-[0.12em] text-slate-400">
                  <th className="px-5 py-2.5 font-semibold">Name</th>
                  <th className="px-3 py-2.5 font-semibold">Prefix</th>
                  <th className="px-3 py-2.5 font-semibold">Scopes</th>
                  <th className="px-3 py-2.5 font-semibold">Last used</th>
                  <th className="px-5 py-2.5 text-right font-semibold" />
                </tr>
              </thead>
              <tbody className="divide-y divide-line/70">
                {(query.data ?? []).map((key) => (
                  <tr key={key.id} className="text-[11.5px]">
                    <td className="px-5 py-3 font-medium text-slate-700">{key.name}</td>
                    <td className="px-3 py-3 font-mono text-[10.5px] text-slate-500">{key.prefix}…</td>
                    <td className="px-3 py-3">
                      <div className="flex flex-wrap gap-1">
                        {key.scopes.map((scope) => (
                          <span key={scope} className="rounded bg-slate-100 px-1.5 py-0.5 text-[9.5px] text-slate-500">
                            {scope}
                          </span>
                        ))}
                      </div>
                    </td>
                    <td className="px-3 py-3 text-[10.5px] text-slate-400">
                      {key.lastUsedAt ? formatDateTime(key.lastUsedAt) : 'Never'}
                    </td>
                    <td className="px-5 py-3 text-right">
                      {key.revoked ? (
                        <span className="text-[10px] font-medium text-slate-400">Revoked</span>
                      ) : (
                        <button
                          type="button"
                          onClick={() => {
                            if (window.confirm(`Revoke “${key.name}”?`)) revokeMutation.mutate(key.id)
                          }}
                          className="inline-flex items-center gap-1 rounded-md px-2 py-1 text-[10.5px] font-semibold text-rose-600 transition hover:bg-rose-50"
                        >
                          <Trash2 className="h-3 w-3" />
                          Revoke
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </div>
  )
}

function SecurityTab() {
  const { user } = useAuth()
  const { toast } = useToast()
  const queryClient = useQueryClient()
  const [setup, setSetup] = useState<{ secret: string; otpauthUrl: string } | null>(null)
  const [code, setCode] = useState('')
  const [disableCode, setDisableCode] = useState('')

  const usersQuery = useQuery({ queryKey: ['users'], queryFn: api.listUsers })
  const me = (usersQuery.data ?? []).find((member) => member.id === user?.id)
  const enabled = Boolean(me?.totpEnabled)

  const setupMutation = useMutation({
    mutationFn: api.setupTotp,
    onSuccess: (data) => setSetup(data),
    onError: (error: Error) => toast(error.message, 'error'),
  })

  const enableMutation = useMutation({
    mutationFn: () => api.enableTotp(code),
    onSuccess: () => {
      setCode('')
      setSetup(null)
      queryClient.invalidateQueries({ queryKey: ['users'] })
      toast('Two-factor authentication enabled.')
    },
    onError: (error: Error) => toast(error.message, 'error'),
  })

  const disableMutation = useMutation({
    mutationFn: () => api.disableTotp(disableCode),
    onSuccess: () => {
      setDisableCode('')
      queryClient.invalidateQueries({ queryKey: ['users'] })
      toast('Two-factor authentication disabled.')
    },
    onError: (error: Error) => toast(error.message, 'error'),
  })

  function copy(text: string, label: string) {
    void navigator.clipboard?.writeText(text).then(() => toast(`${label} copied.`))
  }

  return (
    <div className="space-y-5">
      <Card title="Two-factor authentication" description="TOTP codes are verified at login using a time-based one-time password.">
        <div className="flex items-center gap-3 rounded-xl border border-line bg-[#fafafb] px-3.5 py-3">
          <span className={`flex h-9 w-9 items-center justify-center rounded-lg ${enabled ? 'bg-emerald-100 text-emerald-700' : 'bg-slate-200 text-slate-500'}`}>
            <ShieldCheck className="h-4 w-4" />
          </span>
          <div className="flex-1">
            <p className="text-[12.5px] font-semibold text-slate-800">
              {enabled ? 'Two-factor authentication is on' : 'Two-factor authentication is off'}
            </p>
            <p className="text-[11px] text-slate-500">
              {enabled
                ? 'You will be asked for a six-digit code at every sign-in.'
                : 'Add a second factor to protect admin actions and API keys.'}
            </p>
          </div>
          <span className={`rounded-full px-2 py-0.5 text-[10px] font-semibold ${enabled ? 'bg-emerald-100 text-emerald-700' : 'bg-slate-200 text-slate-500'}`}>
            {enabled ? 'Enabled' : 'Disabled'}
          </span>
        </div>

        {!enabled && !setup && (
          <div className="mt-4">
            <button type="button" className={buttonPrimary} onClick={() => setupMutation.mutate()} disabled={setupMutation.isPending}>
              {setupMutation.isPending ? <Loader2 className="h-4 w-4 animate-spin" /> : <Lock className="h-4 w-4" />}
              Set up authenticator
            </button>
          </div>
        )}

        {!enabled && setup && (
          <div className="mt-4 rounded-xl border border-brand-100 bg-brand-50/50 p-4">
            <p className="text-[12px] font-semibold text-brand-700">1. Add this secret to your authenticator</p>
            <div className="mt-2 flex flex-wrap items-center gap-2">
              <code className="rounded-md bg-white px-2.5 py-1.5 font-mono text-[12px] tracking-[0.2em] text-slate-700 ring-1 ring-brand-100">
                {setup.secret}
              </code>
              <button type="button" className={buttonSecondary} onClick={() => copy(setup.secret, 'Secret')}>
                <Copy className="h-3.5 w-3.5" />
                Copy
              </button>
              <button type="button" className={buttonSecondary} onClick={() => copy(setup.otpauthUrl, 'otpauth URL')}>
                <Copy className="h-3.5 w-3.5" />
                Copy URI
              </button>
            </div>
            <p className="mt-2 break-all font-mono text-[9.5px] leading-4 text-brand-400">{setup.otpauthUrl}</p>
            <p className="mt-3 text-[12px] font-semibold text-brand-700">2. Enter the current six-digit code</p>
            <div className="mt-2 flex items-center gap-2">
              <input
                className="w-36 rounded-lg border border-brand-200 bg-white px-3 py-2 font-mono text-lg tracking-[0.3em] text-slate-800 outline-none transition focus:border-brand-400 focus:ring-4 focus:ring-brand-500/10"
                inputMode="numeric"
                maxLength={6}
                value={code}
                onChange={(event) => setCode(event.target.value.replace(/\D/g, ''))}
                placeholder="000000"
              />
              <button
                type="button"
                className={buttonPrimary}
                disabled={code.length !== 6 || enableMutation.isPending}
                onClick={() => enableMutation.mutate()}
              >
                {enableMutation.isPending && <Loader2 className="h-4 w-4 animate-spin" />}
                <Check className="h-4 w-4" />
                Enable 2FA
              </button>
            </div>
          </div>
        )}

        {enabled && (
          <div className="mt-4 flex flex-wrap items-end gap-2 border-t border-line pt-4">
            <Field label="Disable with a current code">
              <input
                className="w-36 rounded-lg border border-line bg-white px-3 py-2 font-mono text-lg tracking-[0.3em] text-slate-800 outline-none transition focus:border-brand-400 focus:ring-4 focus:ring-brand-500/10"
                inputMode="numeric"
                maxLength={6}
                value={disableCode}
                onChange={(event) => setDisableCode(event.target.value.replace(/\D/g, ''))}
                placeholder="000000"
              />
            </Field>
            <button
              type="button"
              className={buttonSecondary}
              disabled={disableCode.length !== 6 || disableMutation.isPending}
              onClick={() => disableMutation.mutate()}
            >
              {disableMutation.isPending ? <Loader2 className="h-4 w-4 animate-spin" /> : <Lock className="h-4 w-4" />}
              Disable 2FA
            </button>
          </div>
        )}
      </Card>

      <Card title="Session security" description="How DeskPilot protects this workspace.">
        <ul className="space-y-2.5 text-[12px] text-slate-600">
          {[
            'Short-lived JWT access tokens with single-flight refresh rotation.',
            'Refresh-token reuse revokes the whole family and forces a new sign-in.',
            'Every API request is scoped to the tenant from the authenticated principal.',
            'Admin mutations are written to the append-only audit log with diffs.',
          ].map((item) => (
            <li key={item} className="flex items-start gap-2">
              <Check className="mt-0.5 h-3.5 w-3.5 shrink-0 text-emerald-500" />
              {item}
            </li>
          ))}
        </ul>
      </Card>
    </div>
  )
}

function SlaTab() {
  const query = useQuery({ queryKey: ['sla-policies'], queryFn: api.listSlaPolicies })

  return (
    <Card
      title="SLA policies"
      description="Targets are measured in business minutes. The scheduler flags breaches and publishes realtime events."
    >
      {query.isPending ? (
        <LoadingBlock label="Loading SLA policies" />
      ) : query.isError ? (
        <ErrorState message="SLA policies could not be loaded." onRetry={() => void query.refetch()} />
      ) : (
        <div className="-mx-5 overflow-x-auto">
          <table className="w-full min-w-[620px] text-left">
            <thead>
              <tr className="border-b border-line bg-[#fafafb] text-[9px] uppercase tracking-[0.12em] text-slate-400">
                <th className="px-5 py-2.5 font-semibold">Policy</th>
                <th className="px-3 py-2.5 font-semibold">Priority</th>
                <th className="px-3 py-2.5 font-semibold">First response</th>
                <th className="px-3 py-2.5 font-semibold">Resolution</th>
                <th className="px-5 py-2.5 font-semibold">Business hours</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-line/70">
              {(query.data ?? []).map((policy) => (
                <tr key={policy.id} className="text-[11.5px]">
                  <td className="px-5 py-3 font-medium text-slate-700">{policy.name}</td>
                  <td className="px-3 py-3">
                    <span className="rounded-md bg-slate-100 px-1.5 py-0.5 text-[10px] font-semibold text-slate-600">
                      {humanize(policy.priority)}
                    </span>
                  </td>
                  <td className="px-3 py-3 tabular-nums text-slate-600">{formatMinutes(policy.firstResponseMinutes)}</td>
                  <td className="px-3 py-3 tabular-nums text-slate-600">{formatMinutes(policy.resolutionMinutes)}</td>
                  <td className="px-5 py-3 text-[10.5px] text-slate-400">
                    {policy.timezone} · {policy.workdayStart}:00–{policy.workdayEnd}:00 · {policy.workdays}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <p className="mt-4 flex items-center gap-1.5 text-[10.5px] text-slate-400">
        <TimerReset className="h-3.5 w-3.5" />
        Redis ZSET timers are rebuilt from Postgres, so timer loss only delays breach detection.
      </p>
    </Card>
  )
}

function Card({
  title,
  description,
  action,
  children,
}: {
  title: string
  description: string
  action?: ReactNode
  children: ReactNode
}) {
  return (
    <section className="rounded-2xl border border-line bg-white p-5 shadow-card">
      <div className="mb-4 flex flex-wrap items-start justify-between gap-2">
        <div>
          <h3 className="text-[13px] font-semibold tracking-[-0.01em] text-slate-900">{title}</h3>
          <p className="mt-1 max-w-xl text-[10.5px] leading-5 text-slate-500">{description}</p>
        </div>
        {action}
      </div>
      {children}
    </section>
  )
}
