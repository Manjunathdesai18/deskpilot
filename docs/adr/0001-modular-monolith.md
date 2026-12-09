# ADR-0001: Modular monolith with one extracted AI worker

- **Status:** Accepted
- **Date:** 2026-12-07
- **Deciders:** DeskPilot engineering

## Context

DeskPilot serves a small-team support workflow: ingest email, apply SLA timers,
triage with an LLM, and stream updates to agents. The domain is tightly coupled —
tickets, comments, SLA clocks, and audit entries change together and must commit
atomically. The team is small, and the deployment target is a handful of
containers.

The AI path has different operational characteristics from request serving:
model calls take seconds rather than milliseconds, can time out, need retries,
and scale independently of HTTP traffic. A single slow provider should not block
email ingestion or hold database transactions open.

## Decision

Build the API as a **Spring Modulith modular monolith** with enforced boundaries:

- `identity`, `tickets`, `sla`, `knowledge`, `ai`, `notifications`, `analytics`,
  `audit`, and `shared` are application modules.
- Each module owns its entities and exposes a narrow public API; `internal`
  packages are not imported across modules.
- `ApplicationModules.verify()` runs as a unit test, so boundary violations fail
  CI rather than eroding architecture silently.
- One process, one database schema, one transaction boundary for ticket writes.

Extract exactly **one** deployable: the `ai-worker`, a Kafka consumer that calls
the API's token-protected internal triage endpoint. The API can also run triage
in-process (`AI_IN_PROCESS=true`) for local development, using the same service.

## Consequences

**Positive**

- Ticket, comment, audit, outbox, and real-time rows commit in one transaction.
  There is no distributed transaction or saga to reason about.
- Local development is one command. Debugging crosses no network boundary.
- Module tests catch accidental coupling before it becomes a rewrite.
- Triage triggers are retried independently of ingestion; a worker outage
  produces lag and dead letters instead of failing the inbound webhook.

**Negative**

- Modules share a JVM and database connection pool; a pathological query can
  still affect the API as a whole.
- Independent deployment of a module requires extraction work later.
- The worker calls back into the API rather than reading the database directly,
  adding one network hop. This is intentional: tenant scoping, guardrails, and
  audit stay in one place.
- The provider call executes inside the API's internal triage endpoint, so slow
  model responses still occupy API request threads. The worker decouples the
  trigger and retry path, not the provider latency. Extracting the provider call
  into the worker is the next step if triage volume grows.

## Alternatives considered

- **Microservices per domain.** Rejected: distributed transactions for ticket
  writes, more deployment surface, and no scaling need at this stage.
- **Triage inside the API only.** Rejected for the Docker profile: retry storms
  and event fan-out would share request threads with ticket APIs. The current
  worker still re-enters the API for the provider call, so this is a partial
  mitigation rather than a full extraction.
- **Worker writes the database directly.** Rejected: duplicates tenant-scoping
  and guardrail logic, and bypasses the audit trail.
