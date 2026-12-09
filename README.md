<!--
  DeskPilot README
  - Replace placeholders marked TODO as you build.
  - Keep every published metric honest and reproducible; link the script that produced it.
  - If the repo name or GitHub username differs, update the badge URLs below.
-->

# DeskPilot

**AI-native support desk for small teams.**

[![CI](https://github.com/Manjunathdesai18/deskpilot/actions/workflows/ci.yml/badge.svg)](https://github.com/Manjunathdesai18/deskpilot/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Java 21](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot 3.5](https://img.shields.io/badge/Spring_Boot-3.5-6DB33F?logo=springboot&logoColor=white)
![React 19](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black)
![Status](https://img.shields.io/badge/status-in_development-yellow)

> Customer emails become tickets. An SLA engine enforces deadlines. An AI triage pipeline categorises, prioritises, and drafts replies with citations. Agents work a real-time inbox — all inside strict tenant boundaries.

![DeskPilot agent inbox](docs/screenshots/inbox.png)

## A look inside

| Sign in | Analytics |
| --- | --- |
| ![DeskPilot sign-in](docs/screenshots/login.png) | ![Analytics dashboard](docs/screenshots/analytics.png) |
| **Knowledge base** | **Audit log** |
| ![Knowledge base](docs/screenshots/knowledge.png) | ![Audit log](docs/screenshots/audit.png) |
| **Settings** | **Command palette** |
| ![Settings](docs/screenshots/settings.png) | ![Command palette](docs/screenshots/command-palette.png) |

## Demo

DeskPilot runs locally with Docker Compose. A hosted demo is not deployed yet; the URLs below are the local defaults.

- **App:** http://localhost:5173
- **Demo account:** `admin@deskpilot.dev` / `Demo123!` — seeded, read-write
- **API docs:** http://localhost:8080/swagger-ui.html

> The demo workspace ships with 55 tickets, three agent accounts, a read-only viewer, and 10 knowledge-base articles so AI triage and SLA flows are visible immediately.

---

## Why this exists

DeskPilot is a portfolio project built to demonstrate production backend patterns end to end:

- Multi-tenant data isolation that is tested, not assumed.
- Idempotent email ingestion under retries and duplicates.
- Event-driven processing with a transactional outbox.
- SLA breach detection at scale without polling every row.
- AI triage with guardrails, citations, and a reproducible evaluation set.
- Real-time fan-out with reconnect and event replay.

It is intentionally **not** a commercial product. Non-goals: billing, a mobile app, and an embeddable chat widget.

---

## Features

### Core

- **Multi-tenant workspaces** — Admin / Agent / Viewer roles, invite flow, per-tenant settings.
- **Email-to-ticket ingestion** — inbound provider webhook; dedupe on `Message-ID` + tenant; subject and body stored with the ticket.
- **Ticket lifecycle** — status, priority, assignee, tags, threaded comments, internal notes, close/reopen.
- **SLA policies** — per-priority first-response and resolution targets, evaluated against per-policy business hours and workdays.
- **AI triage** — category, priority, sentiment, and a suggested reply with knowledge-base citations and a confidence score.
- **Real-time agent inbox** — Server-Sent Events with `Last-Event-ID` replay and presence.
- **Command palette** — `⌘K` / `Ctrl+K` to jump between pages, search conversations, and compose a ticket without leaving the keyboard.
- **Analytics dashboard** — first response time, resolution time, SLA compliance, volume by category.
- **Audit log** — append-only actor/action/entity trail with JSON diffs.
- **API keys** — hashed, scoped, revocable; rate-limited per key.

### Security

- JWT access tokens with tenant claims; refresh-token rotation.
- Password hashing with BCrypt; optional TOTP for admins.
- Rate limiting on auth and ingestion endpoints (in-process fixed window; Redis-backed limiting is the scale-out step).
- Tenant-scoped queries enforced in the data layer, with cross-tenant access tests.

---

## Architecture

```mermaid
flowchart LR
    subgraph Client
        UI["React 19 + TypeScript"]
    end

    subgraph Platform["DeskPilot platform"]
        API["Spring Boot API<br/>modular monolith"]
        WORKER["AI worker<br/>Spring Boot"]
    end

    PG[("PostgreSQL 16")]
    REDIS[("Redis 7")]
    KAFKA[["Kafka / Redpanda"]]
    AI["AI provider<br/>Ollama or OpenAI"]
    MAIL["Inbound email<br/>provider webhook"]

    UI <-->|"REST + SSE"| API
    MAIL --> API
    API --> PG
    API --> REDIS
    API -->|"transactional outbox"| KAFKA
    KAFKA --> WORKER
    WORKER -->|"internal triage endpoint"| API
    API --> AI
    API -->|"ticket.triaged"| KAFKA
```

The API is a **modular monolith** (Spring Modulith) with enforced module boundaries: `identity`, `tickets`, `sla`, `knowledge`, `ai`, `notifications`, `analytics`, `audit`, `shared`. A single **AI worker** consumes `ticket.created` events and calls the API's internal triage endpoint, keeping retries out of the ingestion request path while tenant scoping, guardrails, and audit stay in one place. The provider call itself still executes in the API; extracting it into the worker is tracked as a scale-out step, not claimed as done.

Writes and events commit atomically through an **outbox table**; Kafka carries `ticket.created`, `ticket.triaged`, `ticket.replied`, and `sla.breached`. Consumers are idempotent on event ID. The real-time layer writes every event to a persisted log for replay and broadcasts to connected agents in-process; Redis pub/sub is the seam for multi-instance fan-out.

### Tech stack

| Layer | Technology |
| --- | --- |
| Backend | Java 21, Spring Boot 3.5, Spring Security, Spring Data JPA, Spring Modulith, Flyway |
| Data | PostgreSQL 16, Redis 7 |
| Messaging | Kafka (Redpanda locally), transactional outbox |
| AI | Deterministic heuristic engine, or any OpenAI-compatible API (Ollama / OpenAI) |
| Frontend | React 19, TypeScript, Vite, TanStack Query, Tailwind CSS |
| Real-time | Server-Sent Events with `Last-Event-ID` replay |
| Testing | JUnit 5, MockMvc, Vitest, k6 |
| Observability | Micrometer, Prometheus, Grafana |
| Delivery | Docker Compose, GitHub Actions, optional Fly.io / Vercel deploy |

---

## Engineering decisions

### 1. Modular monolith, one worker — [ADR-0001](docs/adr/0001-modular-monolith.md)

Module boundaries are verified in CI with Spring Modulith; extraction is possible later without a rewrite. The AI worker is the only separate deployable because triage retries and event consumption should scale independently of the HTTP API. It currently calls back into the API's internal endpoint, so provider latency still lands on API threads — an explicit trade-off documented in the ADR.

### 2. Transactional outbox — [ADR-0004](docs/adr/0004-transactional-outbox.md)

A ticket write and its event commit in the same database transaction. A relay publishes to Kafka with at-least-once semantics; consumers dedupe on `event_id`. No dual-write problem, no lost events on crash.

### 3. Redis sorted sets for SLA timers — [ADR-0002](docs/adr/0002-sla-timer-design.md)

Due timestamps live in a Redis ZSET. A worker pops due tickets with `ZRANGEBYSCORE` and marks breaches in batches — O(log n) per operation, no full-table polling. The ZSET is rebuilt from Postgres on startup, so a Redis flush delays nothing permanently.

### 4. Tenant isolation in depth — [ADR-0003](docs/adr/0003-tenant-isolation.md)

Every aggregate carries `tenant_id`. Repositories only expose tenant-qualified lookups, cross-tenant access returns 404 rather than leaking existence, and the test suite attempts reads and writes across tenants on every run. Postgres RLS is the planned defence-in-depth layer, documented in [ADR-0003](docs/adr/0003-tenant-isolation.md).

### 5. AI guardrails with an eval set

Triage uses structured JSON output validated against a schema. Below a confidence threshold, the ticket routes to human triage instead of guessing. Suggested replies must cite knowledge-base article IDs, and every provider call has a token and latency budget.

![AI triage with citations](docs/screenshots/ai-triage.png)

Accuracy will be measured on a hand-labelled 100-ticket target set; the methodology, guardrails, and `_pending_` results live in [docs/ai-eval.md](docs/ai-eval.md).

---

## Measured results

<!--
  Replace _pending_ with measured values after the load tests.
  Link the script or eval doc that produced each number. Never publish invented metrics.
-->

| Metric | Result | How it is measured |
| --- | --- | --- |
| Email ingestion throughput | _pending_ | `loadtest/ingest.js` (k6) |
| Ticket list API p95 latency | _pending_ | `loadtest/browse.js` (k6, seeded workspace) |
| SLA breach detection lag @ 100k active tickets | _pending_ | Scheduler metrics; dedicated 100k-ticket scenario not yet committed |
| Concurrent SSE agents supported | _pending_ | `deskpilot_sse_connections` gauge; dedicated k6 SSE scenario not yet committed |
| AI triage macro-F1 | _pending_ | `docs/ai-eval.md` (harness pending) |
| AI suggested-reply acceptance (human-rated sample) | _pending_ | `docs/ai-eval.md` (harness pending) |

---

## Quick start

**Prerequisites:** Docker Desktop (8 GB RAM free), Git. JDK 21, Node 22, and Ollama are only needed for local development without Docker.

```bash
git clone https://github.com/Manjunathdesai18/deskpilot.git
cd deskpilot
cp .env.example infra/.env       # Compose reads .env from the Compose project directory
docker compose -f infra/docker-compose.yml up --build
```

> The `.env` file must sit next to `infra/docker-compose.yml`; the file at the
> repository root is a template, not the file Compose loads.

First boot runs Flyway migrations and seeds the demo workspace (~60 seconds).

| Service | URL |
| --- | --- |
| Web app | http://localhost:5173 |
| API | http://localhost:8080 |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Mailpit (outbound email) | http://localhost:8025 |
| Redpanda Console | http://localhost:8081 |
| Grafana | http://localhost:3001 |
| Prometheus | http://localhost:9090 |

**Demo login:** `admin@deskpilot.dev` / `Demo123!` — local only.

To simulate an inbound customer email locally, use the dev-only endpoint:

```bash
curl -X POST http://localhost:8080/api/v1/dev/inbound-email \
  -H "Content-Type: application/json" \
  -d '{"from":"priya@example.com","subject":"Refund for order #1042","body":"Hi, I was charged twice..."}'
```

---

## Local development (without Docker for the app)

```bash
# Infrastructure only
docker compose -f infra/docker-compose.yml up -d postgres redis redpanda redpanda-init mailpit

# API
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local

# AI worker
cd ai-worker
./mvnw spring-boot:run -Dspring-boot.run.profiles=local

# Frontend
cd frontend
npm install
npm run dev
```

Run each process in its own terminal. On Windows, use `.\mvnw.cmd` instead of `./mvnw`.

For local AI inference:

```bash
ollama pull llama3.1:8b
ollama serve
```

Set `AI_PROVIDER=openai` with `OPENAI_API_KEY`, or `AI_PROVIDER=ollama` for a local OpenAI-compatible server. The default `heuristic` provider needs no model server.

### Configuration

| Variable | Default | Description |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | `docker` in Compose; `local` standalone | Spring profile |
| `DATABASE_URL` | `jdbc:postgresql://postgres:5432/deskpilot` | Postgres JDBC URL |
| `POSTGRES_USER` / `POSTGRES_PASSWORD` | `deskpilot` | Database credentials |
| `REDIS_URL` | `redis://redis:6379` | Redis connection |
| `KAFKA_BOOTSTRAP_SERVERS` | `redpanda:9092` | Kafka bootstrap servers |
| `JWT_SECRET` | dev-only default | Signing secret — set a real value outside dev |
| `AI_PROVIDER` | `heuristic` | `heuristic`, `ollama`, or `openai` |
| `AI_MODEL` | `llama3.1:8b` | Provider model ID |
| `OPENAI_API_KEY` | — | Required when `AI_PROVIDER=openai` |
| `AI_CONFIDENCE_THRESHOLD` | `0.75` | Below this, triage routes to a human |

---

## API

- OpenAPI JSON: `GET /v3/api-docs`
- Swagger UI: `/swagger-ui.html`

| Method | Path | Purpose |
| --- | --- | --- |
| `POST` | `/api/v1/tickets` | Create a ticket manually |
| `GET` | `/api/v1/tickets` | List with filters, cursor pagination |
| `GET` | `/api/v1/tickets/{id}` | Ticket detail |
| `POST` | `/api/v1/tickets/{id}/reply` | Agent reply (sends email) |
| `GET` | `/api/v1/tickets/stream` | SSE stream with `Last-Event-ID` replay |
| `POST` | `/api/v1/knowledge` | Ingest a knowledge-base article |
| `GET` | `/api/v1/analytics/summary` | Dashboard aggregates |
| `POST` | `/api/v1/dev/inbound-email` | Dev-only email simulator |

---

## Testing

| Layer | Tooling | Command |
| --- | --- | --- |
| Unit + API | JUnit 5, MockMvc, AssertJ | `cd backend && ./mvnw test` |
| Worker | JUnit 5, Mockito | `cd ai-worker && ./mvnw test` |
| Frontend | Vitest, Testing Library | `cd frontend && npm test` |
| Load | k6 | `k6 run loadtest/ingest.js` |

The default suite runs against in-memory H2 and needs no Docker daemon. Testcontainers is declared in the backend POM, but no Docker-backed PostgreSQL/Redis suite is wired in yet.

Coverage is not yet enforced in CI. CI runs the backend, worker, and frontend suites on every pull request, plus CodeQL and Dependabot updates.

---

## Observability

- Actuator endpoints: `/actuator/health`, `/actuator/prometheus`.
- Grafana dashboards for ingestion, SLA breaches, AI latency, worker throughput, and SSE connections are provisioned from `infra/grafana/dashboards`.
- Ticket metrics are tagged by source and breach type. A ticket's path through the outbox, worker, and reply is visible in structured logs; distributed tracing is a planned addition, not a current claim.

---

## Deployment

The deploy workflow is optional and inactive until secrets are configured. With `FLY_API_TOKEN`, it deploys the API and worker images to Fly.io; with `VERCEL_DEPLOY_HOOK`, it triggers a Vercel frontend build. Managed Postgres (Neon) and Redis (Upstash) are the intended production backing services, configured through `DATABASE_URL` and `REDIS_URL`. Nothing has been deployed from this repository yet.

```bash
fly launch --no-deploy
fly secrets set JWT_SECRET=... AI_PROVIDER=openai OPENAI_API_KEY=...
fly deploy
```

Set `DATABASE_URL` and `REDIS_URL` to the managed instances, and let Flyway migrate on boot. On `main`, the GitHub Actions release workflow builds images for GHCR and deploys the API and worker to Fly.io when `FLY_API_TOKEN` is configured; the frontend deployment is triggered through a Vercel deploy hook when `VERCEL_DEPLOY_HOOK` is set.

---

## Project structure

```text
deskpilot/
├── backend/
│   └── src/main/java/dev/deskpilot/
│       ├── identity/        # tenants, users, roles, API keys
│       ├── tickets/         # ticket aggregate, comments, ingestion
│       ├── sla/             # policies, timers, breach events
│       ├── knowledge/       # articles, keyword retrieval
│       ├── ai/              # triage client, guardrails, eval hooks
│       ├── notifications/   # email and in-app delivery
│       ├── analytics/       # dashboard read models
│       ├── audit/           # append-only audit trail
│       ├── bootstrap/       # demo workspace seeder
│       └── shared/          # outbox, errors, security plumbing
├── ai-worker/               # Kafka consumer and triage client
├── frontend/                # React 19 + TypeScript inbox
├── infra/
│   ├── docker-compose.yml
│   ├── grafana/
│   └── prometheus/
├── loadtest/                # k6 scenarios
├── docs/
│   ├── adr/                 # architecture decision records
│   ├── ai-eval.md
│   └── screenshots/
└── .github/workflows/       # CI, CodeQL, deploy
```

---

## Roadmap

### MVP

- [x] Multi-tenant workspaces with Admin / Agent / Viewer roles
- [x] Email ingestion with idempotent dedupe
- [ ] Ticket lifecycle, threaded comments, attachments <br/> _lifecycle and comments shipped; attachments pending_
- [x] SLA policies and breach detection (Redis sorted sets, database fallback)
- [x] AI triage and suggested replies with citations
- [x] Real-time inbox (SSE + replay)
- [x] Analytics dashboard
- [x] Audit log and API keys

### Next

- [ ] Production inbound email: provider webhook, `Message-ID` threading, attachments
- [ ] Hybrid retrieval with pgvector and a checked-in AI eval harness
- [ ] Auto-assignment by agent load and skills
- [ ] Customer portal with magic-link ticket access
- [ ] Notification center, Slack delivery, and per-user preferences
- [ ] SAML SSO, SCIM provisioning, and outbound webhooks
- [ ] OpenTelemetry tracing across the outbox, Kafka, and worker
- [ ] Postgres RLS, retention policies, and GDPR deletion workflows

### Stretch

- [ ] CSAT surveys
- [ ] Macros and custom fields
- [ ] Saved views and bulk actions
- [ ] Dark mode and installable PWA

---

## Architecture decision records

- [ADR-0001 — Modular monolith over microservices](docs/adr/0001-modular-monolith.md)
- [ADR-0002 — SLA timers with Redis sorted sets](docs/adr/0002-sla-timer-design.md)
- [ADR-0003 — Tenant isolation strategy](docs/adr/0003-tenant-isolation.md)
- [ADR-0004 — Transactional outbox for events](docs/adr/0004-transactional-outbox.md)

---

## Contributing

Issues and pull requests are welcome. For larger changes, open an issue first so the approach can be discussed. Run `./mvnw verify` and `npm test` before submitting a PR.

## License

[MIT](LICENSE)

## Contact

**Manjunath Desai** — full-stack Java engineer, Bengaluru

- Email: [manjunathdesai9900@gmail.com](mailto:manjunathdesai9900@gmail.com)
- GitHub: [github.com/Manjunathdesai18](https://github.com/Manjunathdesai18)
- LinkedIn: [linkedin.com/in/manjunathdesai18](https://linkedin.com/in/manjunathdesai18)
