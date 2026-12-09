import { API_BASE, ApiError } from './api'
import { accessToken } from './session'

export interface StreamEvent {
  id: string | null
  type: string
  data: unknown
  /** True for frames replayed from the persisted log after a reload or reconnect. */
  replayed?: boolean
}

interface ConnectOptions {
  lastEventId: string | null
  signal: AbortSignal
  onEvent: (event: StreamEvent) => void
  onOpen: () => void
}

interface ParsedFrame {
  id: string | null
  type: string
  data: string
}

function parseBlock(lines: string[]): ParsedFrame | null {
  let id: string | null = null
  let type = 'message'
  let data = ''
  let hasData = false

  for (const line of lines) {
    if (line.startsWith(':') || line.length === 0) continue
    const colon = line.indexOf(':')
    const field = colon === -1 ? line : line.slice(0, colon)
    let value = colon === -1 ? '' : line.slice(colon + 1)
    if (value.startsWith(' ')) value = value.slice(1)
    switch (field) {
      case 'id':
        id = value
        break
      case 'event':
        type = value
        break
      case 'data':
        data = hasData ? `${data}\n${value}` : value
        hasData = true
        break
      default:
        break
    }
  }

  if (!hasData && type === 'message') return null
  return { id, type, data }
}

export async function connectTicketStream({
  lastEventId,
  signal,
  onEvent,
  onOpen,
}: ConnectOptions): Promise<void> {
  const headers: Record<string, string> = { Accept: 'text/event-stream' }
  const token = accessToken()
  if (token) headers.Authorization = `Bearer ${token}`
  const params = new URLSearchParams()
  if (lastEventId) params.set('lastEventId', lastEventId)
  const suffix = params.toString() ? `?${params.toString()}` : ''

  const response = await fetch(`${API_BASE}/api/v1/tickets/stream${suffix}`, {
    headers,
    signal,
    cache: 'no-store',
  })
  if (response.status === 401) {
    throw new ApiError('Stream authorization expired', 401, 'unauthorized')
  }
  if (!response.ok || !response.body) {
    throw new ApiError(`The live stream could not be opened (${response.status}).`, response.status)
  }
  onOpen()

  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  let block: string[] = []

  try {
    while (!signal.aborted) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      const lines = buffer.split(/\r?\n/)
      buffer = lines.pop() ?? ''
      for (const line of lines) {
        if (line === '') {
          const frame = parseBlock(block)
          block = []
          if (frame) {
            let payload: unknown = frame.data
            try {
              payload = JSON.parse(frame.data)
            } catch {
              // A plain-text keepalive or comment is still forwarded as-is.
            }
            onEvent({ id: frame.id, type: frame.type, data: payload })
          }
        } else {
          block.push(line)
        }
      }
    }
  } finally {
    reader.releaseLock()
  }
}
