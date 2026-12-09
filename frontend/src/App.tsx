import { useEffect, type ReactNode } from 'react'
import { Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { useAuth } from './lib/auth'
import { Spinner } from './components/ui'
import AppShell from './components/AppShell'
import LoginPage from './pages/LoginPage'
import InboxPage from './pages/InboxPage'
import TicketPage from './pages/TicketPage'
import KnowledgePage from './pages/KnowledgePage'
import AnalyticsPage from './pages/AnalyticsPage'
import AuditPage from './pages/AuditPage'
import SettingsPage from './pages/SettingsPage'

function FullScreenLoader() {
  return (
    <div className="flex min-h-screen flex-col items-center justify-center gap-3 bg-[#f5f6fa]">
      <Spinner className="h-7 w-7" />
      <p className="text-[12px] text-slate-400">Restoring your workspace…</p>
    </div>
  )
}

function RequireAuth() {
  const { session, restoring } = useAuth()
  if (restoring) return <FullScreenLoader />
  if (!session) return <Navigate to="/login" replace />
  return <AppShell />
}

function AdminOnly({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  if (user?.role !== 'ADMIN') return <Navigate to="/" replace />
  return <>{children}</>
}

function LoginRoute() {
  const { session, restoring } = useAuth()
  if (restoring) return <FullScreenLoader />
  if (session) return <Navigate to="/" replace />
  return <LoginPage />
}

function ScrollToTop() {
  const { pathname } = useLocation()
  useEffect(() => {
    window.scrollTo({ top: 0, behavior: 'auto' })
  }, [pathname])
  return null
}

function NotFound() {
  return (
    <div className="mx-auto max-w-lg px-6 py-24 text-center">
      <p className="text-[11px] font-semibold uppercase tracking-[0.2em] text-indigo-500">404</p>
      <h1 className="mt-2 text-2xl font-semibold text-slate-900">This page flew away</h1>
      <p className="mt-2 text-sm text-slate-500">The link may be stale. Head back to the shared inbox.</p>
      <a
        href="/"
        className="mt-6 inline-flex rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-500"
      >
        Back to inbox
      </a>
    </div>
  )
}

export default function App() {
  return (
    <>
      <ScrollToTop />
      <Routes>
        <Route path="/login" element={<LoginRoute />} />
        <Route element={<RequireAuth />}>
          <Route path="/" element={<InboxPage />} />
          <Route path="/tickets/:id" element={<TicketPage />} />
          <Route path="/knowledge" element={<KnowledgePage />} />
          <Route path="/analytics" element={<AnalyticsPage />} />
          <Route
            path="/audit"
            element={
              <AdminOnly>
                <AuditPage />
              </AdminOnly>
            }
          />
          <Route path="/settings" element={<SettingsPage />} />
          <Route path="*" element={<NotFound />} />
        </Route>
      </Routes>
    </>
  )
}
