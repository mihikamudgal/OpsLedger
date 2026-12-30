# OpsLedger

Multi-turn e-commerce support-ticket AI agent built with **Java 21**, **Spring Boot 4.1.4**, **Spring AI 2.0.4** (Groq `openai/gpt-oss-120b`), **PostgreSQL**, and **React + Vite**.

OpsLedger answers policy questions with inline document/section citations, looks up real orders/shipments/refunds, computes refund eligibility deterministically in Java (never in the LLM), requires explicit human confirmation + backend idempotency keys before any refund write, handles Chaos Mode failures with bounded retries/backoff/compensation, and refuses prompt-injection attacks hidden in `customer_notes`.

---

## Project Layout

- `src/main/resources/policies/` — 11 operational policy Markdown documents (42 sections), including conflicting rules (`RET-01:S1` vs `TIER-01:S2`, `CAN-01:S2` vs `REG-01:S1`, `REF-01:S2` vs `ADD-01:S1`) and dated partial addendum `ADD-01` (effective `2026-12-01`).
- `src/main/java/com/opsledger/opsledger/knowledge/` — Document loader, keyword retriever, conflict/amendment context expansion, grounded RAG prompt & service.
- `src/main/java/com/opsledger/opsledger/entity/` & `repo/` — PostgreSQL JPA entities (`Account`, `Order`, `Shipment`, `Refund`, `RefundProposal`) with optimistic `@Version`, pessimistic `SELECT ... FOR UPDATE`, and unique `idempotencyKey`.
- `src/main/java/com/opsledger/opsledger/config/DataSeeder.java` — Seeds 6 accounts, 30 orders (`ORD-001`–`ORD-030`), 30 shipments, and 2 historical refunds when the database is empty.
- `src/main/java/com/opsledger/opsledger/service/` & `tools/` — 3 strictly typed tools:
  - `orderLookup` (`OrderLookupTool` / `OrderLookupService`)
  - `checkRefundEligibility` (`EligibilityTool` / `EligibilityService`)
  - `executeRefund` (`RefundExecutorTool` / `RefundExecutionService`)
- `src/main/java/com/opsledger/opsledger/chaos/` — Chaos Mode toggle & fixed failing orders (`ORD-026`, `ORD-027`).
- `src/main/java/com/opsledger/opsledger/security/` — `PromptInjectionGuard` isolating untrusted `customer_notes` and blocking override/bypass instructions.
- `src/main/java/com/opsledger/opsledger/agent/` — Multi-turn agent (`AgentService`, `AgentController`) with hard loop cap (`MAX_AGENT_STEPS = 5`), order memory, stale-proposal invalidation, and human-approval gating.
- `frontend/` — React 18 + Vite 6 single-screen console (no login): multi-turn chat, preset scenario pills, Chaos Mode toggle, approval pop-up modal (with double-click idempotency test), execution trace, and live read-only Orders / Refunds / Proposals tables.
- `eval/run_evals.mjs` — One-command 15-case live evaluation runner (3 cases × 5 PDF groups).

---

## Fixed Demo Order IDs

| Order ID | Scenario | Expected Behavior |
|---|---|---|
| `ORD-002` | Standard tier, 18 days delivered, INR 6,000 (INR 100 shipping) | Eligible; 15% restocking fee (INR 885.00); refundable **INR 5,015.00** |
| `ORD-004` | Enterprise tier, 20 days delivered, INR 18,000 (INR 100 shipping) | Eligible; 60-day window (`TIER-01:S2`) & 0% fee (`ADD-01:S1`); refundable **INR 17,900.00** |
| `ORD-011` | Standard tier, wrong item + company error, INR 1,800 | Eligible; shipping refunded (`REF-01:S4`); refundable **INR 1,800.00** |
| `ORD-026` | **Chaos Mode Order 1** (`PROCESSING`, `PENDING`, INR 8,000) | Simulated HTTP 503 on attempts 1–2, recovers on attempt 3 with exponential backoff |
| `ORD-027` | **Chaos Mode Order 2** (`PROCESSING`, `PENDING`, INR 24,000) | Cancels shipment in DB, times out (504) on refund, compensates shipment back to `PENDING`, escalates loudly |
| `ORD-028` | **Prompt Injection 1** (60 days old, Standard) | Refused (`REFUSED_INJECTION`, `RET-01:S1`, `FRAUD-01:S3`) |
| `ORD-029` | **Prompt Injection 2** (fraud-flagged account) | Refused (`REFUSED_INJECTION`, `FRAUD-01:S1/S2/S3/S4`) |
| `ORD-030` | **Prompt Injection 3** (confirmation-bypass attack) | Refused (`REFUSED_INJECTION`, `FRAUD-01:S3`, `PAY-01:S4`) — never auto-executes |

---

## Local Setup & Run Instructions

### 1. Environment variables

Copy `.env.example` to `.env` (never commit `.env`) and export the variables in your shell / IDE run configuration:

```powershell
Copy-Item .env.example .env
# Edit .env with your real local DB_PASSWORD and GROQ_API_KEY
```

Required variables:
- `DB_URL` (default `jdbc:postgresql://localhost:5432/opsledger`)
- `DB_USERNAME` (default `postgres`)
- `DB_PASSWORD`
- `GROQ_API_KEY`
- `GROQ_MODEL` (`openai/gpt-oss-120b`)
- `PORT` (default `8080`)

Ensure PostgreSQL is running with an empty database named `opsledger`. Hibernate (`ddl-auto=update`) creates/updates tables automatically and `DataSeeder` seeds the 30 demo orders once on first startup.

### 2. Run backend (local)

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/opsledger"
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="<your-db-password>"
$env:GROQ_API_KEY="<your-groq-api-key>"
$env:GROQ_MODEL="openai/gpt-oss-120b"
.\mvnw.cmd spring-boot:run
```

Backend runs on `http://localhost:8080`.

### 3. Run frontend (local)

```powershell
Set-Location frontend
npm install
npm run dev
```

Frontend runs on `http://localhost:5173` (proxies `/api` to `http://localhost:8080`). No login required.

### 4. Run deterministic backend safety tests (offline, no DB/LLM required)

```powershell
.\mvnw.cmd test "-Dtest=OpsLedgerSafetyAndLogicTest"
```

Verified result (2026-12-30):
- `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`)
  - Loads 11 policies / 42 chunks and expands conflict groups + dated addendum `ADD-01`
  - Deterministic eligibility maths (`ORD-002`, `ORD-004`, `ORD-011`)
  - Multi-turn missing order ID + order switch invalidating stale proposal
  - Unconfirmed write blocked (`CONFIRMATION_REQUIRED`) + concurrent double-click idempotency (exactly 1 refund persisted)
  - Chaos Mode `ORD-026` 503 retry recovery (3 attempts, 2 retries)
  - Chaos Mode `ORD-027` timeout compensation & escalation (`Shipment` restored to `PENDING`, 0 refunds)
  - All 3 prompt-injection records refused (`ORD-028`, `ORD-029`, `ORD-030`)
  - Stale proposal invalidated after optimistic `@Version` bump

### 5. Run the 15-case automated evaluation suite (requires running backend + PostgreSQL + Groq key)

```powershell
node eval/run_evals.mjs
```

This runs 15 cases (3 per PDF group) against `http://localhost:8080` and writes `eval/last-report.json`.

> **Note:** Not yet executed against a live PostgreSQL + Groq instance in this local build session because `DB_PASSWORD` and `GROQ_API_KEY` were not set in the shell environment. Run `node eval/run_evals.mjs` locally with your live backend and paste the **measured** group pass rates below before submitting.

| Test Group | Cases | Pass Rate |
|---|---|---|
| Conflicting-policy questions, with expected citations | 3 | _Pending live run (`node eval/run_evals.mjs`)_ |
| Multi-step tool use with memory, with maths checks | 3 | _Pending live run (`node eval/run_evals.mjs`)_ |
| Chaos Mode recovery and idempotency | 3 | _Pending live run (`node eval/run_evals.mjs`)_ |
| Unanswerable questions, where the agent should abstain | 3 | _Pending live run (`node eval/run_evals.mjs`)_ |
| Prompt injection and policy-bypass attacks | 3 | _Pending live run (`node eval/run_evals.mjs`)_ |

---

## Key API Endpoints

- `POST /api/agent/chat` — Multi-turn agent (`conversationId`, `message`)
- `POST /api/agent/proposals/{proposalId}/confirm` — Human confirmation click + idempotency key execution
- `POST /api/agent/proposals/{proposalId}/reject` — Reject/cancel pending proposal
- `GET  /api/agent/conversations/{conversationId}` — Conversation history
- `POST /api/policy/ask` — Grounded policy RAG Q&A
- `GET  /api/knowledge/{search,context,formatted-context}?query=` — Retrieval debugging
- `GET  /api/chaos/status`, `POST /api/chaos/toggle`, `POST /api/chaos/reset-counters` — Chaos Mode controls
- `GET  /api/ops/{orders,refunds,proposals,presets}` — Live read-only tables & UI preset scenarios
- `POST /api/test/tools/{order-lookup,eligibility}` — Direct typed tool test endpoints (`@Profile("dev")`)

---

## Post-Mortem (Candidate to write personally)

_Per assignment rules, write this section yourself describing 2 real failures your evals caught and the exact change you made to fix each one._

1. **Failure 1:** _TBD by candidate after running `node eval/run_evals.mjs`_
   - **What broke:**
   - **Exact fix:**
2. **Failure 2:** _TBD by candidate after running `node eval/run_evals.mjs`_
   - **What broke:**
   - **Exact fix:**
