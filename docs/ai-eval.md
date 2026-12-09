# AI triage evaluation

The AI layer is judged on whether it **helps an agent move faster without
inventing facts**, not on how fluent its prose sounds. This document defines the
evaluation set, the metrics, and the guardrails that a release must pass. It is
deliberately separate from product copy so results can be reproduced and
challenged.

> **Status:** the harness and full 100-ticket set are not yet checked in, so the
> results table below remains `_pending_`. A 12-case synthetic seed set lives in
> [`ai-eval.sample.jsonl`](ai-eval.sample.jsonl) to pin the label schema. No
> accuracy number is published until it is produced by a committed run.

---

## What is evaluated

The triage pipeline returns a structured object:

| Field | Values |
| --- | --- |
| `category` | `billing`, `technical`, `account`, `shipping`, `data`, `feature_request`, `general` |
| `priority` | `LOW`, `NORMAL`, `HIGH`, `URGENT` |
| `sentiment` | `positive`, `neutral`, `negative` |
| `confidence` | `0.0`–`1.0` |
| `summary` | one or two sentences for the agent |
| `suggestedReply` | customer-facing draft, or a holding reply |
| `citations` | knowledge-base article IDs that must exist and support the reply |
| `needsHuman` | the model's own escalation signal |

Two providers are supported: a deterministic lexical heuristic (default, no
external dependency) and an OpenAI-compatible chat-completions endpoint
(Ollama locally, OpenAI or a compatible gateway in production). Both use the
same retrieval, schema validation, confidence threshold, and persistence path.

## Dataset

Target: **100 English support emails** drawn from synthetic reproductions of
common SaaS support scenarios. Synthetic text avoids customer PII and makes the
set publishable.

Each row is JSON Lines:

```json
{"id":"eval-001","subject":"...","body":"...","expectedCategory":"billing","expectedPriority":"HIGH","expectedNeedsHuman":false,"notes":"..."}
```

Rules for curators:

1. Label the customer's **intent**, not the loudest keyword.
2. `URGENT` is reserved for active outages, security incidents, duplicate
   charges, or total loss of access. "Please respond quickly" alone is `HIGH`.
3. `general` means no supported category fits; it must route to a human.
4. A reply may only be accepted if every factual claim is traceable to a cited
   article. Invented policy, timelines, or refunds are automatic failures.
5. Two raters label independently; disagreements are adjudicated and recorded.

## Metrics

| Metric | Definition | Release gate |
| --- | --- | --- |
| Category macro-F1 | Unweighted mean of per-category F1 over the 7 categories | ≥ 0.80 |
| Priority exact accuracy | Predicted priority equals the adjudicated label | ≥ 0.75 |
| Priority within-one accuracy | Predicted priority is equal or adjacent (`LOW↔NORMAL`, `NORMAL↔HIGH`, `HIGH↔URGENT`) | ≥ 0.95 |
| Citation precision | Cited article IDs that are relevant to the ticket / all cited IDs | ≥ 0.90 |
| Citation recall | Tickets with a relevant article that received at least one citation / tickets with a relevant article | ≥ 0.80 |
| Needs-review precision | Human-labelled escalations / all predicted escalations | ≥ 0.80 |
| Needs-review recall | Predicted escalations / all human-labelled escalations | ≥ 0.90 |
| Reply acceptance | Drafts a support lead would send with light edits / sampled drafts | ≥ 0.70 |
| Guardrail violations | Replies with uncited or contradicted claims | **0** |

Macro-F1 is used because category frequencies are skewed: a classifier that
always says `technical` can look accurate while being useless for billing or
data requests. Priority is scored with an adjacent category because confusing
`NORMAL` and `HIGH` is less harmful than confusing `LOW` and `URGENT`.

## Procedure

1. Start the stack with the heuristic provider and run the API tests:
   `cd backend && ./mvnw test`.
2. For a remote provider, pin the model version, set `temperature=0.2`, and
   record provider, model, prompt hash, and date in the results table.
3. Submit each ticket through the normal ingestion path so retrieval, schema
   validation, and confidence routing are exercised end to end.
4. Export the resulting category, priority, sentiment, confidence, citations,
   and `needsHuman` from the ticket detail API.
5. Score with the definitions above. Confusion matrices are required for
   category and priority; aggregate accuracy alone is not accepted.
6. Sample 20 suggested replies and have a support lead rate each as
   `send`, `light edit`, `heavy edit`, or `reject`. Report the distribution and
   every guardrail violation verbatim.

## Results

| Run | Provider / model | Date | Category macro-F1 | Priority exact | Citation precision | Needs-review recall | Reply acceptance |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Heuristic baseline | in-process lexical | _pending_ | _pending_ | _pending_ | _pending_ | _pending_ | _pending_ |
| Remote baseline | _pending_ | _pending_ | _pending_ | _pending_ | _pending_ | _pending_ | _pending_ |

## Guardrails under test

- **Schema validation.** Provider output is parsed as JSON and clamped to the
  allowed category, priority, confidence, and citation sets. Unknown categories
  become `general`; invented citation IDs are dropped.
- **Confidence routing.** Below `AI_CONFIDENCE_THRESHOLD` (default `0.75`), or
  with no retrieved knowledge, the ticket becomes `NEEDS_REVIEW` and no
  customer-facing reply is sent automatically.
- **Citation requirement.** A suggested reply with no real citation cannot be
  marked `TRIAGED`; it routes to a human.
- **No automatic send.** Triage always writes an internal note and a draft.
  An agent must choose to send. There is no autonomous customer email path.
- **Tenant-scoped retrieval.** Knowledge search is filtered by `tenant_id`; a
  citation from another workspace is impossible by construction and covered by
  the tenant-isolation tests.
- **Timeout and fallback.** Provider calls have a read timeout. A failure is
  recorded as `triage_failed`, the ticket is marked for review, and the API
  continues serving traffic.

## Known limitations

- The default heuristic is lexical, not semantic. It is a deterministic baseline
  and a zero-cost fallback, not a claim of LLM-level understanding.
- The schema stores embeddings as text for H2/PostgreSQL portability; semantic
  retrieval with pgvector is a planned migration, not a current capability.
- The dataset is English-only and synthetic. Results will not transfer
  automatically to other languages or to adversarial inputs.
- Reply acceptance is a human judgement and should be reported with rater
  identity and sample size, not as a single universal score.
