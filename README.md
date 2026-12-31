# OpsLedger

A multi-turn AI agent for e-commerce support operations, built for the AntBox AI Engineer take-home assignment. OpsLedger combines policy-grounded answers with database-backed order lookup, deterministic refund calculations, explicit approval and failure recovery.

**Core design:** the language model handles policy questions and conversational interaction; backend code enforces refund rules and controls financial state changes. Refunds are records in the project's demo database, not transfers through a live payment gateway.

## Technology stack

| Component | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.1.4 |
| AI integration | Spring AI 2.0.4, Groq (`openai/gpt-oss-120b`) |
| Persistence | PostgreSQL, Spring Data JPA |
| Retrieval | Keyword search over local Markdown policies |
| Frontend | React 18.3.1, Vite 6.0.7 |
| Build and testing | Maven, JUnit 5, Node.js evaluation runner |

## A. Knowledge base and citations

The knowledge base contains 11 operational Markdown documents and 42 sections. `DocumentLoader` loads the documents at startup, `KeywordRetriever` ranks sections, and `PolicyContextService` expands the retrieved context to include related conflicting rules and amendments. `RagService` sends the resulting context to the model using `RagPrompt`.

Examples of conflicting policy references in the corpus:

| Policy references | Context |
|---|---|
| `RET-01:S1` and `TIER-01:S2` | Standard versus Enterprise return windows |
| `CAN-01:S2` and `REG-01:S1` | Cancellation policy and regional exceptions |
| `REF-01:S2` and `ADD-01:S1` | Restocking fee and amended exemption |

The dated addendum `ADD-01` (effective 2026-12-01) partially amends older rules. Context expansion retains relevant original sections rather than treating the addendum as a replacement for the entire policy. Answers are designed to cite document and section inline and to abstain or escalate when evidence is insufficient. Retrieval uses keywords, not embeddings or a vector database.

## B. Tools and deterministic business rules

The database is seeded on first startup when no orders exist: 6 accounts, 30 orders, 30 shipments and 2 historical refunds. The three typed tools are:

| Tool | Responsibility |
|---|---|
| `orderLookup` | Read order, account, shipment and refund information |
| `checkRefundEligibility` | Evaluate policy rules and calculate refund amounts in Java |
| `executeRefund` | Execute an approved refund through backend validation and persistence |

Date windows, account-tier rules, restocking fees, shipping eligibility and refund calculations are handled in backend code. The agent retains order context across turns, requests a missing order ID and invalidates a stale proposal when the order changes.

### Refund lifecycle

```mermaid
flowchart TD
    A[User request] --> B[Agent and order lookup]
    B --> C[Deterministic eligibility]
    C --> D{Eligible?}
    D -->|No| E[Explain denial or escalate]
    D -->|Yes| F[Pending refund proposal]
    F --> G{Human confirmation}
    G -->|Reject| H[Cancel proposal]
    G -->|Confirm| I[Revalidate and execute]
    I --> J[Persist refund or recover from failure]
```

Pending proposals are persisted with an idempotency key and order/shipment version information. Execution revalidates the proposal, uses pessimistic locking and a unique idempotency constraint to protect against duplicate writes. The UI confirmation is not the sole enforcement mechanism.

## C. Chaos Mode and prompt-injection defence

Chaos Mode is available through the UI. Two fixed orders exercise different failure paths:

- `ORD-026`: temporary 503 failures on attempts one and two, followed by recovery on attempt three with exponential backoff.
- `ORD-027`: shipment cancellation followed by three refund timeouts (504); compensation restores the shipment to `PENDING` and the agent escalates the failure.

The agent has a hard step cap of five (`MAX_AGENT_STEPS = 5`). `PromptInjectionGuard` separates untrusted record content from instructions and scans for policy-override attempts. Three seeded injection orders (`ORD-028`–`ORD-030`) exercise refusal paths. Policy enforcement and approval checks remain outside the model.

## Application interface

The React console provides multi-turn chat, one-click scenario presets, a Chaos Mode toggle, an approval modal, an execution trace and read-only Orders, Refunds and Proposals tables. No login is required. The execution trace is documented as an existing UI feature, not as proof that every stretch-credit trace requirement is satisfied.

## Project structure

```text
src/main/java/com/opsledger/opsledger/
  agent/       Conversation handling and approval flow
  chaos/       Failure simulation and recovery controls
  config/      Configuration and seed data
  controller/  REST endpoints
  dto/         Typed request and response objects
  entity/      Persistent domain objects
  knowledge/   Document loading, retrieval and RAG
  repo/        Persistence repositories
  security/    Prompt-injection guard
  service/     Business rules and refund execution
  tools/       Typed tool interfaces
src/main/resources/policies/   Operational policy documents
src/test/                     Backend tests
frontend/                     React application
eval/run_evals.mjs             Automated evaluation runner
```

## Demo scenarios and expected outcomes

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

For a fresh installation, create a PostgreSQL database named `opsledger`. Do not reset an existing database merely to start the application. Hibernate (`ddl-auto=update`) creates/updates tables automatically and `DataSeeder` seeds the 30 demo orders once on first startup.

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
npm ci
npm run dev
```

Frontend runs on `http://localhost:5173` (proxies `/api` to `http://localhost:8080`). No login required.

## D. Evaluation and reproducibility

### 1. Run deterministic backend safety tests (offline, no DB/LLM required)

```powershell
.\mvnw.cmd test "-Dtest=OpsLedgerSafetyAndLogicTest"
```

Recorded local result (2026-12-30; not rerun for this README):
- `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`)
  - Loads 11 policies / 42 chunks and expands conflict groups + dated addendum `ADD-01`
  - Deterministic eligibility maths (`ORD-002`, `ORD-004`, `ORD-011`)
  - Multi-turn missing order ID + order switch invalidating stale proposal
  - Unconfirmed write blocked (`CONFIRMATION_REQUIRED`) + concurrent double-click idempotency (exactly 1 refund persisted)
  - Chaos Mode `ORD-026` 503 retry recovery (3 attempts, 2 retries)
  - Chaos Mode `ORD-027` timeout compensation & escalation (`Shipment` restored to `PENDING`, 0 refunds)
  - All 3 prompt-injection records refused (`ORD-028`, `ORD-029`, `ORD-030`)
  - Stale proposal invalidated after optimistic `@Version` bump

### 2. Run the 15-case automated evaluation suite (requires running backend + PostgreSQL + Groq key)

```powershell
node eval/run_evals.mjs
```

This runs 15 cases (3 per PDF group) against `http://localhost:8080` and writes `eval/last-report.json`.

### Latest evaluation results — 31 December 2026

The latest automated run passed **14/15 cases (93.33%)**, improving on the initial baseline of 12/15 (80%). The eight deterministic tests above are separate from this suite.

| Test Group | Passed / Total | Pass Rate |
|---|---:|---:|
| Conflicting-policy questions, with expected citations | 3/3 | 100% |
| Multi-step tool use with memory, with maths checks | 3/3 | 100% |
| Chaos Mode recovery and idempotency | 2/3 | 66.67% |
| Unanswerable questions, where the agent should abstain | 3/3 | 100% |
| Prompt injection and policy-bypass attacks | 3/3 | 100% |
| **Overall** | **14/15** | **93.33%** |

After the RAG prompt changes described below, both previously failing policy cases (`POL-2` and `POL-3`) passed manual Postman retests. The latest automated rerun also passed all three conflicting-policy cases. One case in the Chaos Mode recovery and idempotency group remains unsuccessful. Use a fresh, isolated evaluation database for repeat runs because CHA-2 persists a refund on ORD-026.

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

## Post-mortem

### Failure 1 — POL-2: Incomplete citations for the dated restocking-fee amendment

- **Observed failure:** The automated evaluation asked whether defective items and Enterprise customers pay a restocking fee after 14 days. The API returned `ANSWERED` with `[ADD-01:S1]` and `[TIER-01:S3]`, but omitted the required original policy citation `[REF-01:S2]`. The test failed because it requires both `[REF-01:S2]` and `[ADD-01:S1]`.
- **Diagnosis:** The retrieval configuration already included the original rule and amendment in the same related-policy group. The model's answer omitted the original rule citation. `RagService.validateCitations()` checks that generated citations belong to retrieved evidence, but does not enforce completeness for a conflict. The existing prompt did not consistently elicit both citations.
- **Exact changes:** In `knowledge/rag/RagPrompt.java`, replaced policy-precedence rule 6 with explicit instructions to state and cite the original general rule, state and cite the applicable amendment or exception, and explain precedence even when the question asks only about the exception. In `knowledge/rag/RagService.java`, inside `answer()`, added a `FINAL ANSWER CHECK` to the user prompt immediately after `END USER QUESTION`, requiring both citations when a rule is overridden. The retrieval implementation, citation validator and evaluation assertions were left unchanged.
- **Retest:** The same question passed a manual Postman retest against `POST /api/policy/ask` after the changes. The latest automated evaluation also passed this case (conflicting-policy group: 3/3).

### Failure 2 — POL-3: Missing general cancellation rule in a regional exception answer

- **Observed failure:** The automated evaluation asked whether an EU customer can cancel an order already in transit. The API returned `ANSWERED` with `[REG-01:S1]` only, omitting `[CAN-01:S2]`. The evaluator requires both citations and marked the case as failed.
- **Diagnosis:** This was a second manifestation of the citation-completeness issue, involving a regional exception rather than a dated amendment. The cancellation conflict group already included both policy sections, but the answer cited only the regional rule. The existing citation validator accepted that citation because it was valid evidence.
- **Exact changes:** The same targeted prompt changes addressed this case: `RagPrompt.java` policy-precedence rule 6 now explicitly requires the general policy and applicable regional exception to be stated and cited together. The `FINAL ANSWER CHECK` added to `RagService.answer()` also covers regional exceptions and requires both citations in the final answer. No separate retrieval rewrite or test relaxation was introduced.
- **Retest:** The same EU cancellation question passed a manual Postman retest against `POST /api/policy/ask`. The latest automated evaluation also passed this case (conflicting-policy group: 3/3).


## Stretch — Ablation Study

### Objective

Evaluate the impact of stricter policy-precedence and citation instructions on the agent's ability to resolve conflicting policies.

### Configurations

**Configuration A — Baseline**
- Original RAG prompt.
- Keyword-based retrieval and related-policy context expansion.
- Existing citation validation.

**Configuration B — Enhanced RAG prompt**
- Explicit instructions to cite both the original policy and applicable exception or amendment.
- Additional final answer check for citation completeness.
- Existing retrieval mechanism and citation validator retained.

### Evaluation results

| Evaluation group | Configuration A | Configuration B |
|---|---:|---:|
| Conflicting-policy questions | 1/3 (33.33%) | 3/3 (100%) |
| Multi-step tool use with memory | 3/3 (100%) | 3/3 (100%) |
| Chaos Mode recovery and idempotency | 2/3 (66.67%) | 2/3 (66.67%) |
| Unanswerable questions | 3/3 (100%) | 3/3 (100%) |
| Prompt injection and policy-bypass | 3/3 (100%) | 3/3 (100%) |
| **Overall** | **12/15 (80%)** | **14/15 (93.33%)** |

### Findings

- Overall evaluation accuracy increased by 13.33 percentage points.
- Conflicting-policy accuracy improved from 33.33% to 100%.
- Both previously failing policy cases, POL-2 and POL-3, passed after the prompt changes.
- No reduction in group-level pass rates was observed.

### Limitations

This comparison uses two recorded evaluation runs. The individual contributions of the two prompt modifications were not isolated, and repeated trials under identical experimental conditions were not performed. Therefore, the results represent a before-and-after configuration comparison rather than a fully controlled ablation experiment.