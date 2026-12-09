import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  ArrowRight,
  Check,
  CheckCircle2,
  Eye,
  EyeOff,
  Gauge,
  Headphones,
  KeyRound,
  Loader2,
  Lock,
  Mail,
  Radio,
  ShieldCheck,
  Sparkles,
} from 'lucide-react'
import { ApiError } from '../lib/api'
import { useAuth } from '../lib/auth'

const FEATURES = [
  {
    icon: Sparkles,
    title: 'Grounded AI',
    copy: 'Triage, summaries and drafts built from your own knowledge base.',
  },
  {
    icon: Gauge,
    title: 'Honest SLAs',
    copy: 'Business-hours timers, breach detection and a full audit trail.',
  },
  {
    icon: Radio,
    title: 'Live inbox',
    copy: 'Every agent sees the same real-time state, with replay on reconnect.',
  },
]

const DEMO_ACCOUNTS = [
  { role: 'Admin', email: 'admin@deskpilot.dev', icon: ShieldCheck },
  { role: 'Agent', email: 'maya@deskpilot.dev', icon: Headphones },
  { role: 'Viewer', email: 'viewer@deskpilot.dev', icon: Eye },
]

export default function LoginPage() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [email, setEmail] = useState('admin@deskpilot.dev')
  const [password, setPassword] = useState('Demo123!')
  const [totpCode, setTotpCode] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [needsTotp, setNeedsTotp] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  async function onSubmit(event: FormEvent) {
    event.preventDefault()
    setError(null)
    setSubmitting(true)
    try {
      await login(email, password, totpCode || undefined)
      navigate('/', { replace: true })
    } catch (caught) {
      if (caught instanceof ApiError && caught.code === 'totp_required') {
        setNeedsTotp(true)
        setError('Enter the six-digit code from your authenticator app.')
      } else if (caught instanceof ApiError && caught.code === 'invalid_totp') {
        setNeedsTotp(true)
        setError('That code is not valid. Try the current one from your authenticator.')
      } else {
        setError(caught instanceof Error ? caught.message : 'Sign in failed. Please try again.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  function useDemo(accountEmail: string) {
    setEmail(accountEmail)
    setPassword('Demo123!')
    setTotpCode('')
    setNeedsTotp(false)
    setError(null)
  }

  return (
    <div className="flex min-h-screen bg-[#fafafb]">
      <div className="relative hidden w-[56%] flex-col overflow-hidden bg-ink-950 px-10 py-9 text-white lg:flex xl:px-14 2xl:px-20">
        <div className="login-glow absolute inset-0" />
        <div className="login-grid absolute inset-0" />
        <div className="login-noise pointer-events-none absolute inset-0" />
        <div className="pointer-events-none absolute -right-20 top-1/3 h-72 w-72 rounded-full bg-brand-500/20 blur-[100px]" />

        <div className="relative flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-indigo-400 via-brand-500 to-fuchsia-500 shadow-lg shadow-brand-600/30">
              <Sparkles className="h-[17px] w-[17px]" />
            </span>
            <div>
              <p className="text-[14px] font-semibold tracking-[-0.01em]">DeskPilot</p>
              <p className="text-[8.5px] font-medium uppercase tracking-[0.22em] text-white/30">Support OS</p>
            </div>
          </div>
          <span className="inline-flex items-center gap-1.5 rounded-full border border-white/[0.08] bg-white/[0.03] px-2.5 py-1 text-[10px] font-medium text-white/45">
            <span className="h-1.5 w-1.5 rounded-full bg-emerald-400" />
            Demo workspace online
          </span>
        </div>

        <div className="relative my-auto max-w-[620px] py-12">
          <span className="inline-flex items-center gap-2 rounded-full border border-indigo-300/15 bg-indigo-400/[0.08] px-3 py-1 text-[10.5px] font-medium tracking-wide text-indigo-200/80">
            <span className="h-1 w-1 rounded-full bg-indigo-300" />
            Multi-tenant · event-driven · grounded AI
          </span>
          <h1 className="mt-7 text-[52px] font-semibold leading-[1.02] tracking-[-0.035em] text-balance xl:text-[60px]">
            Support that
            <span className="block font-serif text-[60px] font-normal italic leading-[1.05] tracking-[-0.01em] text-indigo-200 xl:text-[70px]">
              flies itself.
            </span>
          </h1>
          <p className="mt-5 max-w-[480px] text-[14px] leading-7 text-white/45">
            DeskPilot triages every conversation, keeps SLAs honest, and gives agents a shared inbox that
            updates in real time. Every AI suggestion is grounded in your own knowledge.
          </p>

          <div className="relative mt-10 max-w-[510px]">
            <div className="absolute -inset-3 rounded-[26px] bg-gradient-to-br from-brand-400/20 via-transparent to-sky-400/10 blur-2xl" />
            <div className="animate-float relative rounded-[20px] border border-white/[0.09] bg-white/[0.045] p-1.5 shadow-2xl shadow-black/40 backdrop-blur-xl">
              <div className="rounded-[15px] bg-white p-4 text-slate-900">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <span className="flex h-6 w-6 items-center justify-center rounded-md bg-gradient-to-br from-violet-500 to-indigo-500 shadow-sm shadow-violet-500/30">
                      <Sparkles className="h-3 w-3 text-white" />
                    </span>
                    <span className="text-[10px] font-semibold uppercase tracking-[0.16em] text-slate-400">
                      AI triage
                    </span>
                    <span className="rounded-full bg-emerald-50 px-1.5 py-0.5 text-[9px] font-semibold text-emerald-700">
                      Auto-routed
                    </span>
                  </div>
                  <span className="text-[10px] font-medium tabular-nums text-violet-600">92% confidence</span>
                </div>
                <p className="mt-3 text-[13.5px] font-semibold tracking-[-0.01em]">
                  Charged twice for the Growth plan
                </p>
                <div className="mt-2 flex flex-wrap items-center gap-1.5 text-[9.5px]">
                  <span className="rounded bg-rose-50 px-1.5 py-0.5 font-semibold uppercase tracking-wide text-rose-600">
                    Urgent
                  </span>
                  <span className="rounded bg-slate-100 px-1.5 py-0.5 text-slate-500">Billing</span>
                  <span className="rounded bg-slate-100 px-1.5 py-0.5 text-slate-500">Negative</span>
                  <span className="ml-auto text-slate-400">First response · 14m left</span>
                </div>
                <p className="mt-3 text-[11.5px] leading-[1.65] text-slate-500">
                  Duplicate invoice detected. Refund the second charge to the original card and confirm within the
                  15-minute first-response window.
                </p>
                <div className="mt-3 flex items-center gap-2 rounded-lg border border-slate-100 bg-slate-50/70 px-2.5 py-2 text-[10px] text-slate-500">
                  <CheckCircle2 className="h-3.5 w-3.5 shrink-0 text-emerald-500" />
                  Grounded in “Why was I charged twice?” · 1 citation
                  <span className="ml-auto flex items-center gap-1 rounded bg-white px-1.5 py-0.5 text-[9px] font-medium text-violet-600 ring-1 ring-violet-100">
                    <Sparkles className="h-2.5 w-2.5" />
                    Use draft
                  </span>
                </div>
              </div>
            </div>

            <div className="absolute -bottom-5 -right-3 hidden items-center gap-2 rounded-xl border border-white/10 bg-[#15151a]/95 px-3 py-2 shadow-xl backdrop-blur sm:flex">
              <span className="relative flex h-1.5 w-1.5">
                <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-emerald-400 opacity-60" />
                <span className="relative inline-flex h-1.5 w-1.5 rounded-full bg-emerald-400" />
              </span>
              <span className="text-[10px] font-medium text-white/70">Live inbox · SSE replay</span>
            </div>
          </div>
        </div>

        <div className="relative">
          <div className="grid gap-3 sm:grid-cols-3">
            {FEATURES.map((feature) => (
              <div key={feature.title} className="rounded-xl border border-white/[0.06] bg-white/[0.025] p-3.5">
                <feature.icon className="h-3.5 w-3.5 text-indigo-300/80" />
                <p className="mt-2 text-[11px] font-semibold text-white/80">{feature.title}</p>
                <p className="mt-1 text-[10px] leading-[1.6] text-white/30">{feature.copy}</p>
              </div>
            ))}
          </div>
          <p className="mt-6 text-[9.5px] tracking-wide text-white/20">
            Spring Boot 3.5 · React 19 · PostgreSQL · Kafka · Redis · SSE
          </p>
        </div>
      </div>

      <div className="relative flex flex-1 items-center justify-center px-5 py-10 sm:px-10">
        <div className="pointer-events-none absolute inset-x-0 top-0 h-64 bg-[radial-gradient(ellipse_at_top,rgba(99,102,241,0.06),transparent_70%)]" />
        <div className="relative w-full max-w-[400px]">
          <div className="mb-9 flex items-center gap-2.5 lg:hidden">
            <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-indigo-400 via-brand-500 to-fuchsia-500 shadow-lg shadow-brand-600/20">
              <Sparkles className="h-4 w-4 text-white" />
            </span>
            <div>
              <p className="text-[14px] font-semibold tracking-tight text-slate-900">DeskPilot</p>
              <p className="text-[8.5px] font-medium uppercase tracking-[0.2em] text-slate-400">Support OS</p>
            </div>
          </div>

          <h2 className="text-[28px] font-semibold tracking-[-0.03em] text-slate-900">Welcome back</h2>
          <p className="mt-1.5 text-[13px] text-slate-500">Sign in to the Acme Cloud demo workspace.</p>

          <div className="mt-6 rounded-xl border border-line bg-white p-3 shadow-card">
            <div className="flex items-center justify-between px-0.5">
              <span className="flex items-center gap-1.5 text-[9.5px] font-semibold uppercase tracking-[0.14em] text-slate-400">
                <KeyRound className="h-3 w-3" />
                Demo accounts
              </span>
              <span className="text-[9.5px] text-slate-400">
                Password <span className="font-mono font-medium text-slate-500">Demo123!</span>
              </span>
            </div>
            <div className="mt-2 space-y-1">
              {DEMO_ACCOUNTS.map((account) => {
                const selected = email === account.email
                return (
                  <button
                    key={account.email}
                    type="button"
                    onClick={() => useDemo(account.email)}
                    className={`flex w-full items-center gap-2.5 rounded-lg px-2 py-1.5 text-left transition ${
                      selected ? 'bg-brand-50/80 ring-1 ring-brand-100' : 'hover:bg-slate-50'
                    }`}
                  >
                    <account.icon className={`h-3.5 w-3.5 ${selected ? 'text-brand-600' : 'text-slate-400'}`} />
                    <span className={`w-12 text-[10.5px] font-semibold ${selected ? 'text-brand-700' : 'text-slate-500'}`}>
                      {account.role}
                    </span>
                    <span className="flex-1 truncate text-[11px] text-slate-500">{account.email}</span>
                    {selected && <Check className="h-3.5 w-3.5 text-brand-600" />}
                  </button>
                )
              })}
            </div>
          </div>

          <form onSubmit={onSubmit} className="mt-6 space-y-4">
            <label className="block">
              <span className="mb-1.5 block text-[11.5px] font-semibold text-slate-600">Work email</span>
              <div className="relative">
                <Mail className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
                <input
                  type="email"
                  required
                  autoComplete="email"
                  value={email}
                  onChange={(event) => setEmail(event.target.value)}
                  className="w-full rounded-lg border border-line bg-white py-2.5 pl-9 pr-3 text-[13px] text-slate-800 shadow-[0_1px_2px_rgba(9,9,11,0.03)] outline-none transition placeholder:text-slate-400 focus:border-brand-400 focus:ring-4 focus:ring-brand-500/10"
                  placeholder="you@company.com"
                />
              </div>
            </label>

            <label className="block">
              <span className="mb-1.5 block text-[11.5px] font-semibold text-slate-600">Password</span>
              <div className="relative">
                <Lock className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
                <input
                  type={showPassword ? 'text' : 'password'}
                  required
                  autoComplete="current-password"
                  value={password}
                  onChange={(event) => setPassword(event.target.value)}
                  className="w-full rounded-lg border border-line bg-white py-2.5 pl-9 pr-10 text-[13px] text-slate-800 shadow-[0_1px_2px_rgba(9,9,11,0.03)] outline-none transition placeholder:text-slate-400 focus:border-brand-400 focus:ring-4 focus:ring-brand-500/10"
                  placeholder="••••••••"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((value) => !value)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded-md p-1 text-slate-400 transition hover:bg-slate-100 hover:text-slate-600"
                >
                  {showPassword ? <EyeOff className="h-3.5 w-3.5" /> : <Eye className="h-3.5 w-3.5" />}
                </button>
              </div>
            </label>

            {needsTotp && (
              <label className="block">
                <span className="mb-1.5 block text-[11.5px] font-semibold text-slate-600">Authenticator code</span>
                <input
                  inputMode="numeric"
                  autoComplete="one-time-code"
                  maxLength={6}
                  value={totpCode}
                  onChange={(event) => setTotpCode(event.target.value.replace(/\D/g, ''))}
                  className="w-40 rounded-lg border border-line bg-white px-3 py-2.5 font-mono text-lg tracking-[0.3em] text-slate-800 shadow-[0_1px_2px_rgba(9,9,11,0.03)] outline-none transition focus:border-brand-400 focus:ring-4 focus:ring-brand-500/10"
                  placeholder="000000"
                />
              </label>
            )}

            {error && (
              <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-[12px] leading-5 text-rose-700">
                {error}
              </div>
            )}

            <button
              type="submit"
              disabled={submitting}
              className="group flex w-full items-center justify-center gap-2 rounded-lg bg-ink-950 px-4 py-2.5 text-[13px] font-semibold text-white shadow-[0_1px_2px_rgba(9,9,11,0.2),inset_0_1px_0_rgba(255,255,255,0.08)] transition hover:bg-ink-800 active:scale-[0.995] disabled:cursor-not-allowed disabled:opacity-70"
            >
              {submitting ? <Loader2 className="h-4 w-4 animate-spin" /> : null}
              {submitting ? 'Signing in…' : 'Sign in to DeskPilot'}
              {!submitting && <ArrowRight className="h-3.5 w-3.5 transition-transform group-hover:translate-x-0.5" />}
            </button>
          </form>

          <div className="mt-7 flex items-start gap-2 rounded-lg border border-line/70 bg-white/60 px-3 py-2.5">
            <ShieldCheck className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
            <p className="text-[10px] leading-[1.65] text-slate-400">
              JWT access tokens with rotating refresh tokens · TOTP-ready · tenant-isolated by default. This is a
              demo environment with seeded data.
            </p>
          </div>
        </div>
      </div>
    </div>
  )
}
