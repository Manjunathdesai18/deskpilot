# ADR-0004: Transactional outbox for ticket events

- **Status:** Accepted
- **Date:** 2026-12-07
- **Deciders:** DeskPilot engineering

## Context

Creating a ticket touches several tables (ticket, audit, realtime event) and
must notify downstream consumers: the AI worker, SLA timers, and connected
agents. Publishing to Kafka inside the request handler creates a dual-write
problem: the database commit can succeed while the publish fails, or the
publish can succeed while the transaction rolls back. Either outcome produces
lost or phantom work.

## Decision

Persist events in an **outbox table in the same database transaction** as the
business write.

- `OutboxService.append(...)` writes an envelope: event id, type, tenant id,
  aggregate id, occurred-at, and JSON payload.
- A scheduled relay (`KafkaOutboxRelay`, enabled with
  `deskpilot.kafka.enabled=true`) reads unpublished rows, publishes them to the
  `ticket-events` topic keyed by tenant, and marks `published_at`.
- Delivery is **at-least-once**. If the process dies after publish but before
  the mark, the event is sent again.
- Consumers deduplicate on the envelope `id`. The AI worker keeps a bounded
  in-memory set of seen ids and also calls triage with `force=false`, so a
  duplicate cannot re-run a completed triage.
- Failures leave the row unpublished for the next poll. Poison records on the
  worker side retry with exponential backoff and then go to `ticket-events.DLT`.

Event types currently emitted: `ticket.created`, `ticket.updated`,
`ticket.replied`, `ticket.triaged`, `ticket.sla_started`, and `sla.breached`.

## Consequences

**Positive**

- No dual-write: a committed ticket always has a durable event, and a rolled
  back ticket never emits one.
- The relay can be retried and inspected like any other table.
- Consumers can be added without changing the ticket transaction.
- Dead letters make failures visible instead of silently dropping work.

**Negative**

- Consumers must be idempotent; exactly-once is not promised.
- The relay adds latency (poll interval) between commit and consumption.
- The outbox table needs retention/archival to avoid unbounded growth.
- In-memory consumer dedupe is lost on restart; the API-side idempotency check
  is the durable backstop. A shared dedupe store is a future improvement.

## Alternatives considered

- **Publish directly to Kafka in the request.** Rejected: dual-write.
- **Kafka transactions spanning the database.** Not possible without an XA
  coordinator and a Kafka transaction aware of the JDBC commit.
- **Change data capture (Debezium).** Strong option at larger scale, but adds a
  connector and operational surface before there is a demonstrated need.
