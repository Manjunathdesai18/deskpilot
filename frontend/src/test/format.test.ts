import { describe, expect, it } from 'vitest'
import { formatMinutes, initials, remainingLabel } from '../lib/format'

describe('format helpers', () => {
  it('builds initials from one or two names', () => {
    expect(initials('Maya Iyer')).toBe('MI')
    expect(initials('Manjunath')).toBe('MA')
    expect(initials('  ')).toBe('?')
  })

  it('formats durations across minute, hour, and day boundaries', () => {
    expect(formatMinutes(0)).toBe('0m')
    expect(formatMinutes(42)).toBe('42m')
    expect(formatMinutes(90)).toBe('1h 30m')
    expect(formatMinutes(60 * 26)).toBe('1d 2h')
  })

  it('reports overdue SLA deadlines', () => {
    const past = new Date(Date.now() - 5 * 60_000).toISOString()
    const future = new Date(Date.now() + 90 * 60_000).toISOString()
    expect(remainingLabel(past).overdue).toBe(true)
    expect(remainingLabel(future).overdue).toBe(false)
    expect(remainingLabel(null)).toEqual({ label: 'No SLA', overdue: false })
  })
})
