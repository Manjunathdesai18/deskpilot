import { useEffect, useRef, useState } from 'react'
import { ApiError, api } from './api'
import { connectTicketStream, type StreamEvent } from './sse'

/**
 * Keeps a single authenticated SSE connection alive with cursor-based replay. The access token
 * travels in the Authorization header, which EventSource cannot do, so the stream is read from
 * fetch's ReadableStream and parsed as SSE frames.
 */
export function useTicketStream(onEvent: (event: StreamEvent) => void) {
  const [connected, setConnected] = useState(false)
  const [online, setOnline] = useState(0)
  const handlerRef = useRef(onEvent)
  const lastEventIdRef = useRef<string | null>(null)

  handlerRef.current = onEvent

  useEffect(() => {
    let cancelled = false
    let controller: AbortController | null = null
    let backoff = 1200

    const run = async () => {
      while (!cancelled) {
        controller = new AbortController()
        let live = false
        try {
          await connectTicketStream({
            lastEventId: lastEventIdRef.current,
            signal: controller.signal,
            onOpen: () => {
              setConnected(true)
              backoff = 1200
            },
            onEvent: (event) => {
              if (event.id) lastEventIdRef.current = event.id
              if (event.type === 'connected') {
                const data = event.data as { online?: number } | null
                if (typeof data?.online === 'number') setOnline(data.online)
                return
              }
              if (event.type === 'stream.ready') {
                live = true
                return
              }
              handlerRef.current({ ...event, replayed: !live })
            },
          })
        } catch (error) {
          if (cancelled) return
          if (error instanceof ApiError && error.status === 401) {
            try {
              await api.presence()
            } catch {
              // AuthProvider will clear the session if the refresh token is no longer valid.
            }
          }
        }
        if (cancelled) return
        setConnected(false)
        await new Promise((resolve) => setTimeout(resolve, backoff))
        backoff = Math.min(backoff * 1.7, 15_000)
      }
    }

    void run()
    return () => {
      cancelled = true
      controller?.abort()
    }
  }, [])

  useEffect(() => {
    const interval = window.setInterval(() => {
      api.presence().then((presence) => setOnline(presence.online)).catch(() => undefined)
    }, 30_000)
    return () => window.clearInterval(interval)
  }, [])

  return { connected, online }
}
