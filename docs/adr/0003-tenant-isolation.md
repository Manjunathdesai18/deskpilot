# ADR-0003: Tenant isolation at the application layer, RLS as defence in depth

- **Status:** Accepted
- **Date:** 2026-12-07
- **Deciders:** DeskPilot engineering

## Context

DeskPilot is multi-tenant. A leak between workspaces is a security incident, not
a bug. Every tenant-owned table carries `tenant_id`, but a single missed
`where tenant_id = ?` is enough to expose another customer's tickets.

Options range from separate databases per tenant (strong isolation, high
operational cost) to shared tables with application filters (cheap, relies on
discipline).

## Decision

Use **shared tables with mandatory application-level scoping**, backed by tests:

- JWT access tokens carry `tenantId`; `AuthUser.tenantId()` is the only tenant
  source accepted by controllers. Client-supplied tenant IDs are ignored.
- Repositories expose tenant-qualified lookups (`findByIdAndTenantId`,
  `findByTenantId...`). Services never load an aggregate by primary key alone.
- Cross-tenant reads and writes return **404**, not 403, so the API does not
  reveal that a resource exists in another workspace.
- Inbound webhooks authenticate a tenant by its inbound secret before any write.
- `TenantIsolationApiTest` creates two tenants and attempts cross-tenant list,
  read, reply, update, webhook, knowledge, and team access on every CI run.
- API-key authentication resolves the key to its tenant; keys cannot be replayed
  against another workspace.

PostgreSQL **row-level security is deliberately deferred**. The schema is ready
for it (every table has `tenant_id`), but enabling RLS requires setting a
transaction-local `app.tenant_id` on every pooled connection and auditing every
query path. Shipping half-configured RLS would create false confidence.

## Consequences

**Positive**

- Isolation is enforced in one place per operation and verified by tests.
- No per-tenant migration or connection-pool explosion.
- The 404 policy avoids a cross-tenant existence oracle.
- Future RLS can be layered on without changing the API contract.

**Negative**

- A new repository method that forgets the tenant predicate is a real risk.
  Code review and the cross-tenant test suite are the current controls.
- Analysts with direct database access can see all tenants; production access
  must be restricted separately.
- Very large tenants share indexes with small ones; partition-by-tenant is a
  later scaling option.

## Follow-up

1. Add a PostgreSQL RLS migration with policies keyed on
   `current_setting('app.tenant_id')`.
2. Set the session variable in a connection-level interceptor for every
   authenticated transaction.
3. Run the existing isolation tests against RLS enabled in CI to prove the
   defence in depth rather than assuming it.
