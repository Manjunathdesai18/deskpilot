# ADR-0002: SLA timers in Redis sorted sets, with a database fallback

- **Status:** Accepted
- **Date:** 2026-12-07
- **Deciders:** DeskPilot engineering

## Context

Every ticket receives a first-response deadline and a resolution deadline from
its tenant's SLA policy. The system must find tickets whose deadline has passed
and emit breach events without scanning every open ticket on every tick.

Two deployment modes matter:

- **Local / single node** uses H2 and may not run Redis at all.
- **Docker / production** runs PostgreSQL and Redis 7.

Polling `tickets where due_at < now()` is simple but degrades as the open-ticket
table grows and competes with inbox queries. A Redis sorted set gives
`ZRANGEBYSCORE` in O(log n) and naturally orders work by deadline.

## Decision

Support both timer stores behind `SlaTimerStore`:

1. **Redis ZSET (default when `deskpilot.sla.redis-enabled=true`)**
   - Member: ticket id (tenant encoded in the ticket lookup, not the key).
   - Score: epoch milliseconds of the next deadline.
   - A scheduled tick reads due members with `ZRANGEBYSCORE ... 0 now LIMIT n`,
     recalculates the ticket, marks breaches idempotently, and re-adds the
     resolution deadline when only the first-response target has passed.
   - On startup and periodically, the set is rebuilt from open tickets in
     PostgreSQL, so a Redis flush or failover cannot permanently lose a timer.
2. **Database polling fallback**
   - The same scheduler queries open tickets with due dates in the past.
   - Used for local development and as a safety net if Redis is unavailable.

Breach transitions are persisted on the ticket (`first_response_breached`,
`resolution_breached`) and emitted through the outbox exactly once per
transition. The scheduler is safe to run concurrently because the transition is
guarded by the current persisted state and optimistic locking.

## Consequences

**Positive**

- Due-ticket lookup cost is proportional to due tickets, not all tickets.
- The rebuild path makes Redis a cache, not a source of truth.
- Local development needs no Redis to exercise SLA behaviour.
- Breach events remain auditable and replayable through the outbox.

**Negative**

- Two timer paths must be tested; they can drift in edge cases.
- Redis ZSET members are not tenant-partitioned, so one large tenant can create
  head-of-line pressure in a single tick. Batching limits the impact.
- Clock skew between app instances can move a deadline by seconds. Timestamps
  are stored in UTC and breach detection tolerates a small window.

## Alternatives considered

- **Database polling only.** Rejected as the production default because it
  scans open tickets and couples SLA load to inbox load.
- **One delayed job per ticket (e.g. scheduler table with `SELECT ... FOR UPDATE
  SKIP LOCKED`).** Viable, but more rows and contention than a ZSET for the same
  guarantee.
- **Redis keyspace notifications.** Rejected: delivery is fire-and-forget and
  not durable across failover; Expo backoff and lost events are hard to audit.
