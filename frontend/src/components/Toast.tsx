import { createContext, useCallback, useContext, useMemo, useState, type ReactNode } from 'react'
import { AlertTriangle, CheckCircle2, Info, X } from 'lucide-react'

type ToastTone = 'success' | 'error' | 'info'

interface ToastItem {
  id: number
  message: string
  tone: ToastTone
}

interface ToastValue {
  toast: (message: string, tone?: ToastTone) => void
}

const ToastContext = createContext<ToastValue | null>(null)
let nextToastId = 1

export function ToastProvider({ children }: { children: ReactNode }) {
  const [items, setItems] = useState<ToastItem[]>([])

  const dismiss = useCallback((id: number) => {
    setItems((current) => current.filter((item) => item.id !== id))
  }, [])

  const toast = useCallback(
    (message: string, tone: ToastTone = 'success') => {
      const id = nextToastId++
      setItems((current) => [...current.slice(-3), { id, message, tone }])
      window.setTimeout(() => dismiss(id), tone === 'error' ? 7000 : 4500)
    },
    [dismiss],
  )

  const value = useMemo(() => ({ toast }), [toast])

  return (
    <ToastContext.Provider value={value}>
      {children}
      <div className="pointer-events-none fixed inset-x-0 bottom-5 z-[60] flex flex-col items-center gap-2 px-4">
        {items.map((item) => (
          <div
            key={item.id}
            role="status"
            className="animate-slide-up pointer-events-auto flex w-full max-w-[420px] items-start gap-3 rounded-xl border border-white/[0.08] bg-[#111114] px-4 py-3 text-white shadow-float"
          >
            <span
              className={`mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-md ${
                item.tone === 'success'
                  ? 'bg-emerald-400/10 text-emerald-400'
                  : item.tone === 'error'
                    ? 'bg-rose-400/10 text-rose-400'
                    : 'bg-brand-400/10 text-brand-300'
              }`}
            >
              {item.tone === 'success' && <CheckCircle2 className="h-4 w-4" />}
              {item.tone === 'error' && <AlertTriangle className="h-4 w-4" />}
              {item.tone === 'info' && <Info className="h-4 w-4" />}
            </span>
            <p className="flex-1 text-[12px] leading-5 text-white/75">{item.message}</p>
            <button
              type="button"
              aria-label="Dismiss notification"
              onClick={() => dismiss(item.id)}
              className="rounded-md p-1 text-white/25 transition hover:bg-white/5 hover:text-white/70"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  )
}

export function useToast(): ToastValue {
  const context = useContext(ToastContext)
  if (!context) throw new Error('useToast must be used inside ToastProvider')
  return context
}
