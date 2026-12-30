# OpsLedger — PROJECT_CONTEXT.md

**Handover:** 30 December 2026, 19:53 IST | **Deadline:** 31 December 2026, 12:00 PM IST | **Internal target:** 11:00 AM IST

## 0. Authority, evidence and continuation rules

This is a continuation document for Antigravity, not a greenfield specification. The assignment PDF (`AntBox_AI_Engineer_Assignment(1).pdf`), actual repository, and policy files must be inspected before editing. This handover is reconstructed from recovered project conversations and assignment excerpts, not a checkout of the source code. No full repository or latest Phase 3 pasted source was accessible during preparation. Consequently exact signatures, mappings and paths not recovered are deliberately marked NOT CONFIRMED. Do not turn suggested designs into claims of existing implementation.

Evidence labels: **REPORTED PASS** = user confirmed tests passed in prior conversation, not independently rerun; **ESTABLISHED** = named implementation or decision recovered from history; **IN PROGRESS** = latest work, completion not confirmed; **NOT CONFIRMED** = inspect actual source; **REQUIRED** = assignment obligation, not proof of implementation. Where actual code differs, record the discrepancy and preserve working behavior unless the assignment requires a correction. Never import code or conventions from the unrelated Proxies project.

## 1. Project overview and assignment contract

OpsLedger is a multi-turn operational support-ticket agent. It answers questions using operational policies, retrieves real order/account/shipment/refund data, determines refund eligibility using deterministic backend logic, and performs approved refund actions without duplicate financial effects. A chat-with-PDF app or single-turn tool wrapper is insufficient.

The candidate is completing the AntBox AI Engineer internship assignment in a strict 24-hour window. Approximately 15 hours remain until the internal submission target at the time of handover. Prioritize mandatory requirements (earlier discussion identifies 70 mandatory marks); exact scoring breakdown and any optional requirements must be checked against the PDF.

| Area | Recovered assignment requirements | Status |
|---|---|---|
| A — Knowledge | At least 10 operational documents; at least two conflicting rules; dated partial addendum; keyword or vector retrieval; inline document/section citations for every policy claim and number; abstain/escalate when unsupported | RAG reported pass; exact rubric coverage to verify |
| B — Actions | PostgreSQL or SQLite; 25+ realistic orders, accounts, shipments, past refunds; three strictly typed tools (order lookup, eligibility engine, refund executor); multi-turn missing/changing order ID; confirmation click and idempotency key for every data-changing action | Seed and lookup reported pass; remaining actions in progress |
| C — Reliability/security | Chaos Mode with two fixed failing order IDs; bounded retries/backoff; compensation or escalation; loop cap; refuse three seeded prompt-injection records; policy checks outside LLM | NOT CONFIRMED |
| D — Evaluation | Automated 15-case evaluation runner, group pass rates, two genuine failures and exact fixes in candidate-written README post-mortem | NOT CONFIRMED |
| Submission | Public GitHub repository and live app, both accessible without login; pinned dependencies; `.env.example`; no secrets | NOT CONFIRMED |

Recovered PDF requirement IDs: Chaos `ORD-1029`, `ORD-1030`; injection `ORD-1026`, `ORD-1027`, `ORD-1028`. Existing seed history instead uses `ORD-026`/`ORD-027` for Chaos and `ORD-028`–`ORD-030` for injection. This is a critical discrepancy: verify original PDF, then make required IDs work consistently in seed, tools, UI, tests and README. Preserve existing IDs where feasible; do not silently change all primary keys or add aliases that conceal incorrect test behavior.

## 2. Technology stack

| Layer | Established choice | Version / caveat |
|---|---|---|
| Language | Java | 21 |
| Backend | Spring Boot | exact version NOT CONFIRMED; inspect pom.xml |
| AI | Spring AI, ChatClient | exact version NOT CONFIRMED |
| Provider | Groq | model `openai/gpt-oss-120b` |
| Persistence | PostgreSQL, Spring Data JPA | versions NOT CONFIRMED |
| Retrieval | Local Markdown documents, keyword ranking | no vector DB required |
| Frontend | React, Vite | planned/established stack; installed versions and files NOT CONFIRMED |
| Build | Maven | exact version/wrapper configuration NOT CONFIRMED |
| Testing | JUnit planned, manual RAG/lookup tests | exact test dependencies and test files NOT CONFIRMED |
| IDE | IntelliJ IDEA; handoff to Antigravity | local development |
| Deployment | public live app required | provider NOT CONFIRMED; do not assume Vercel or other Proxies infrastructure |

Do not upgrade Spring Boot/Spring AI blindly. Check BOM, Java compatibility and provider configuration before introducing dependencies. Lombok-style builder usage is evidenced by `Refund.builder()`; actual dependency and annotations must be checked.

## 3. Reconstructed project structure

Base package is exactly `com.opsledger.opsledger` (not `com.opsledger`, not `com.opsledger.opsLedger`). IntelliJ project name was initially `opsLedger`; actual repository root name NOT CONFIRMED. The following is the complete recoverable inventory, not a claim of a complete filesystem listing. Bracketed descriptions are not filenames.

```text
[repository root — verify]
├── pom.xml
├── .env.example                         [established requirement; existence verify]
├── .gitignore                           [verify .env exclusion]
├── README.md                            [submission required; existence verify]
└── src/
    ├── main/
    │   ├── java/com/opsledger/opsledger/
    │   │   ├── [Spring Boot entry point — exact name unknown]
    │   │   ├── agent/                    [package established; files unknown]
    │   │   ├── chaos/                    [package established; files unknown]
    │   │   ├── config/                   [package established; files unknown]
    │   │   ├── controller/               [lookup controller reported; name unknown]
    │   │   ├── dto/                      [root DTO package; lookup/RAG DTO names unknown]
    │   │   ├── entity/
    │   │   │   ├── Account.java
    │   │   │   ├── Order.java
    │   │   │   ├── Shipment.java
    │   │   │   └── Refund.java
    │   │   ├── knowledge/
    │   │   │   ├── model/
    │   │   │   │   ├── PolicyDocument.java
    │   │   │   │   ├── PolicyChunk.java
    │   │   │   │   └── SearchResult.java
    │   │   │   ├── service/
    │   │   │   │   ├── DocumentLoader.java
    │   │   │   │   ├── KeywordRetriever.java
    │   │   │   │   └── PolicyContextService.java
    │   │   │   └── rag/
    │   │   │       ├── RagPrompt.java
    │   │   │       └── RagService.java
    │   │   ├── repo/                     [repositories implemented; exact names unknown]
    │   │   ├── security/                 [package established; files unknown]
    │   │   ├── service/                  [lookup service reported; name unknown]
    │   │   └── tools/                    [typed lookup tool reported; name unknown]
    │   └── resources/
    │       ├── policies/                 [11 Markdown files; 42 expected sections]
    │       └── [application configuration files — exact filenames verify]
    └── [test tree — inspect]
```

Additional established Java type names: `AccountTier`, `OrderStatus`, `ShipmentStatus`, `RefundReason`, `DataSeeder`. Exact package locations of these five types are NOT CONFIRMED. Do not create duplicates based on conventional names. The entity paths above follow the established entity package; verify actual declarations. Frontend directory, component names, exception handlers, utility classes, configuration classes, Maven wrapper and migration paths are NOT AVAILABLE IN CONTEXT. Enumerate them locally, including untracked files, before planning edits.

### 3.1 File responsibilities and dependencies

| File/type | Responsibility | Dependencies / status |
|---|---|---|
| PolicyDocument.java | Document representation | Markdown loader; ESTABLISHED |
| PolicyChunk.java | Section-level retrieval unit | document metadata and section content; ESTABLISHED |
| SearchResult.java | Ranked retrieval result | PolicyChunk/ranking; ESTABLISHED |
| DocumentLoader.java | Load classpath Markdown, parse sections at startup | Spring resources, `@PostConstruct`, regex; REPORTED PASS |
| KeywordRetriever.java | Rank relevant chunks | loaded chunks, token normalization; REPORTED PASS |
| PolicyContextService.java | Expand relevant context with conflicts/amendments and safety rules | retriever, policy metadata; REPORTED PASS |
| RagPrompt.java | Grounded policy-answer instructions | retrieved context, date, citations, abstention; REPORTED PASS |
| RagService.java | Assemble RAG request and call LLM | ChatClient, prompt, context service; REPORTED PASS |
| Account.java | Account data/tier | JPA, AccountTier; entity stage accepted |
| Order.java | Order/payment information | JPA, account/order status; entity stage accepted |
| Shipment.java | Shipment information | JPA, shipment status; entity stage accepted |
| Refund.java | Past and new refund records | JPA, RefundReason; latest amount-field work IN PROGRESS |
| AccountTier.java | Account tier enum | constants NOT CONFIRMED |
| OrderStatus.java | Order status enum | constants NOT CONFIRMED |
| ShipmentStatus.java | Shipment status enum | constants NOT CONFIRMED |
| RefundReason.java | Refund reason enum | constants NOT CONFIRMED |
| DataSeeder.java | Populate realistic dev data | entities, repositories, dev profile; REPORTED PASS before latest edits |
| Lookup DTO/service/tool/controller | Typed order lookup and API exposure | repositories, related entities; REPORTED PASS; exact filenames unknown |
| pom.xml | Maven dependency/build configuration | inspect actual versions; setup accepted |
| policies/*.md | Operational policy corpus | loader and deterministic rule interpretation; 11 files reported |

## 4. Architecture

Existing approach is a layered Spring Boot application with controller, service, repository, entity, DTO, knowledge and tool boundaries. The RAG path and lookup path are established; their integration into a stateful agent and approval flow must be verified or completed. The following diagram deliberately labels the required target flow rather than pretending all components exist.

```mermaid
flowchart TD
    UI[React/Vite UI — verify] --> API[Controllers]
    API --> A[Multi-turn agent — required / verify]
    API --> R[RagService — reported working]
    A --> R
    R --> P[PolicyContextService]
    P --> K[KeywordRetriever]
    K --> D[DocumentLoader]
    D --> MD[11 Markdown policies]
    R --> L[Spring AI ChatClient / Groq]
    A --> T[Typed orderLookup — reported working]
    API --> T
    T --> S[Lookup service]
    S --> J[Repositories]
    J --> DB[(PostgreSQL)]
    A --> E[Deterministic eligibility — verify]
    E --> S
    E --> C[Pending approval — required]
    UI -->|Explicit confirmation click| C
    C --> X[Refund executor — verify]
    X --> E
    X --> J
    X --> H[Chaos / retry / escalation — required]
```

RAG request: question -> retrieval -> metadata-driven context expansion -> grounded prompt -> Groq -> answer with document/section citations or abstention. Lookup request: typed order ID -> service -> repository queries -> order/account/shipment/refund information -> typed response. Exact HTTP mappings and service method signatures must be extracted from actual code.

Target write flow: conversation identifies order and intent -> backend calculates eligibility and amount -> server stores pending proposal -> user explicitly clicks confirmation -> backend validates proposal, current order and idempotency key -> transaction persists refund once -> response reflects actual result. LLM is not authority for financial decisions. Keep read and write operations separate. This write-flow detail is a recommended implementation constraint where existing implementation is absent, not a recovered exact class design.

## 5. Existing implementation details

### 5.1 Phase 1 — Setup (reported complete)

Java 21 Spring Boot Maven project, PostgreSQL database `opsledger`, Spring AI/Groq setup. Environment variables were established for IntelliJ run configuration. A dev profile was explicitly kept active during seeding work. Exact profile configuration and current startup output need inspection. Do not reset the database or change active profile casually.

### 5.2 Phase 2 — Knowledge base and RAG (reported tests passed)

- Corpus: 11 Markdown policy files in `src/main/resources/policies`; expected 42 sections. Original archive `policies.zip` was supplied in earlier conversation, but contents are not accessible in this handover. Actual files are authoritative for policy text, IDs, titles and section headings.
- `DocumentLoader`: startup loading via `@PostConstruct`, resource pattern `classpath*:policies/*.md`, regex section parsing, fail-fast behavior. Exact regex, method names and exception types NOT CONFIRMED. Verify packaged JAR resource loading, not just IDE execution.
- `KeywordRetriever`: established weights title = 5, document title = 2, body = 1; topK = 5; minimum score = 2; stopword filtering and simple plural stemming. Inspect exact scoring implementation and tie ordering. Do not replace with embeddings or introduce a vector database.
- `PolicyContextService`: expands relevant conflict groups, incorporates safety rules, uses metadata-driven `includeAmendments` before group expansion. Preserve expansion order so partial addenda do not override unrelated rules or get omitted when a base policy is retrieved. Inspect metadata representation and exact method signatures.
- `RagPrompt` / `RagService`: Spring AI `ChatClient`, Groq `openai/gpt-oss-120b`; temperature 0.1 was proposed before tests passed, exact effective value NOT CONFIRMED. Date handling uses Asia/Kolkata. Require grounded policy claims, inline document/section citations and abstention/escalation when unsupported. Do not invent policy numbers or citations.
- Tests passed according to user after fixes. Exact questions, expected answers, automated assertions and fixes are NOT AVAILABLE IN CONTEXT. Rerun baseline and add regression coverage rather than assuming complete evaluation compliance.

### 5.3 Phase 3.1 — Entities and repositories (accepted complete)

Known entities: `Account`, `Order`, `Shipment`, `Refund`. Known enums: `AccountTier`, `OrderStatus`, `ShipmentStatus`, `RefundReason`. Repository layer exists in `repo`. User accepted Step 3.1 as complete. Inspect actual entity fields, constructors/builders, mappings and repository methods before any schema changes. Do not invent `Customer`, `Purchase`, `RefundStatus` or alternative names for existing concepts.

### 5.4 Phase 3.2 — Seed data (reported pass)

`DataSeeder` establishes 30 orders, `ORD-001` through `ORD-030`, with accounts, shipments and past refunds. Existing conversation assigned `ORD-026`/`ORD-027` to Chaos and `ORD-028`–`ORD-030` to injection. See assignment-ID discrepancy in section 1. Exact amounts, account tiers, statuses, dates, reasons and injection payloads are NOT AVAILABLE IN CONTEXT. Verify dev profile and repeat startup behavior; avoid duplicate seeds or destructive reinitialization. Confirm actual database count and related records after latest schema edits.

### 5.5 Phase 3.3 — Typed order lookup (reported pass)

Exact tool identifier recovered: `orderLookup`. Typed DTO/service/tool/controller exist per history. Known response field names: `paidAmount`, `shippingFee`, `totalRefunded`. Exact request DTO name, response DTO name, other fields, Java types, endpoint and method signature NOT CONFIRMED. Lookup is read-only; inspect handling for missing/unknown IDs, null shipment/refund data and amount aggregation. Preserve existing response contract when wiring agent/frontend. Do not add a parallel lookup API without need.

### 5.6 Refund eligibility and execution — latest work (in progress)

Recovered business-rule discussion includes 30/60-day windows, 0/15% fees, a Dec 1 2026 exemption, merchandise/shipping breakdown, fraud/payment/confirmation limits. These are rule fragments, not sufficient to implement exact formulas: inspect policy documents for which tier/status/reason each applies to, boundary inclusivity, date precedence, shipping eligibility, fee base, prior refund treatment, fraud escalation and rounding. Do not assume a universal 30-day policy or apply the exemption to every refund.

Latest identifiable code discussion instructed adding `.merchandiseAmount(merchandiseAmount)` and `.shippingAmount(shippingAmount)` to `Refund.builder()`. User asked why an error was showing and later supplied a screenshot and pasted markdown. Exact compiler message, affected caller filename and final fix NOT AVAILABLE IN CONTEXT. Start here: inspect `Refund.java`, builder generation, all `Refund.builder()` calls (including DataSeeder), eligibility service and executor if present. Verify the two fields exist with matching types and naming, check local variables and imports, then compile. Do not assume Lombok is the root cause. Confirm schema compatibility and backfill/seed behavior if new fields are necessary. Preserve existing totals and historical refunds; do not introduce double-counting.

Eligibility must be deterministic and testable without the LLM. Executor must enforce approval and idempotency independently of prompt instructions. Recommended safety design if missing: use existing monetary type or BigDecimal with explicit rounding, revalidate at write time, atomically enforce uniqueness of idempotency key, ensure repeated requests return the same outcome, and reject conflicting reuse. Exact existing transaction and idempotency implementation NOT CONFIRMED.

## 6. Naming and terminology register

Preserve exact identifiers: `com.opsledger.opsledger`, `agent`, `chaos`, `config`, `controller`, `dto`, `entity`, `knowledge`, `repo`, `security`, `service`, `tools`, `knowledge.model`, `knowledge.service`, `knowledge.rag`, `PolicyDocument`, `PolicyChunk`, `SearchResult`, `DocumentLoader`, `KeywordRetriever`, `PolicyContextService`, `RagPrompt`, `RagService`, `Account`, `Order`, `Shipment`, `Refund`, `AccountTier`, `OrderStatus`, `ShipmentStatus`, `RefundReason`, `DataSeeder`, `orderLookup`, `includeAmendments`, `paidAmount`, `shippingFee`, `totalRefunded`, `merchandiseAmount`, `shippingAmount`, `Refund.builder()`, `dev`, `opsledger`.

`includeAmendments` is a recovered identifier associated with metadata-driven expansion; whether it is a field, accessor or method is NOT CONFIRMED. Do not rename it. `orderLookup` is a recovered tool identifier; exact Java method declaration is NOT CONFIRMED. Enum constants, table names, column names, primary key types, repository names, DTO names and remaining tool identifiers must be extracted from source, not guessed. Business terms: order, account, shipment, refund, eligibility, confirmation, idempotency, Chaos Mode, policy conflict, dated addendum, escalation, prompt injection.

## 7. Database schema and relationships

PostgreSQL database `opsledger`. Four known entity types. The conceptual relationship is account/order/shipment/refund; actual cardinalities and ownership annotations are NOT CONFIRMED. Do not use this conceptual model as migration DDL.

| Entity | Known information | Inspect before editing |
|---|---|---|
| Account | AccountTier exists | ID, account fields, tier mapping, relationships |
| Order | OrderStatus exists; lookup exposes paidAmount and shippingFee | actual columns/types, external order ID vs PK, account FK, status/date/payment fields, reserved SQL identifier handling |
| Shipment | ShipmentStatus exists | order FK, cardinality, delivery dates, status mapping |
| Refund | RefundReason exists; builder amount fields under active discussion | PK/FK, total and breakdown columns, timestamps, status if any, idempotency constraint, historical data |

`totalRefunded` is a known lookup response field, not confirmed as a persisted column. `merchandiseAmount` and `shippingAmount` are intended builder fields, not confirmed as existing database columns. No exact table/column names, SQL types, nullability, unique constraints, indexes, enum mapping strategy, migration files or repository queries were recovered. Inspect `@Entity`, `@Table`, `@Id`, `@Column`, `@JoinColumn`, `@Enumerated`, relationship annotations, repositories, schema migrations and actual PostgreSQL catalog. Avoid dropping tables. If idempotency lacks DB enforcement, implement a minimal compatible migration or existing schema-management mechanism after inspection. Verify concurrent duplicate requests, not only sequential duplicates.

## 8. API reference — recoverable contract only

| Operation | HTTP method/URL | Controller/method | Request/response | Status |
|---|---|---|---|---|
| Policy RAG answer | NOT CONFIRMED | exact controller/method unknown; RagService known | question and grounded answer concept; DTO unknown | reported RAG tests passed |
| Order lookup | NOT CONFIRMED | lookup controller exists; exact name unknown | typed order ID; known response fields paidAmount, shippingFee, totalRefunded | reported pass |
| Eligibility | NOT CONFIRMED | inspect existing service/tool | typed inputs and deterministic decision required; exact DTO unknown | in progress/verify |
| Refund execution | NOT CONFIRMED | inspect existing service/tool | typed request, approval and idempotency required | in progress/verify |
| Multi-turn conversation | NOT CONFIRMED | inspect agent/controller | state across turns required | verify |
| Confirmation | NOT CONFIRMED | inspect existing controller | explicit click and server validation required | verify |
| Chaos Mode | NOT CONFIRMED | inspect chaos package | fixed failure cases required | verify |

HTTP status codes, auth requirements, path/query parameters, validation annotations, response envelopes and exception handlers are NOT AVAILABLE IN CONTEXT. Enumerate `@RequestMapping`, `@GetMapping`, `@PostMapping` and other mappings, inspect DTOs and security filter chain, then document actual API contracts. Public demo must work without login; this does not mean write endpoints should bypass confirmation or validation. Do not introduce login as a prerequisite for grading. Do not fabricate endpoints based on this table.

## 9. Configuration and dependencies

| Setting | Established value / placeholder |
|---|---|
| DB_URL | `jdbc:postgresql://localhost:5432/opsledger` (illustrative local URL; exact host/port verify) |
| DB_USERNAME | `<database-user>` (postgres was suggested if default) |
| DB_PASSWORD | `<database-password>` |
| GROQ_API_KEY | `<groq-api-key>` |
| GROQ_MODEL | `openai/gpt-oss-120b` |
| Active profile | `dev` during current development |
| Time zone | `Asia/Kolkata` for RAG date context |
| Policy resource pattern | `classpath*:policies/*.md` |

Exact application property keys, Spring AI provider/base URL, API path configuration, DDL mode, logging levels, CORS allowed origins, security rules, server port and production config NOT CONFIRMED. Inspect all `application*` files and IntelliJ run settings. Never copy actual credentials into handover, logs, README, frontend bundles or Git. `.env.example` must contain placeholders; `.env` must be ignored. Note Spring Boot does not automatically load arbitrary `.env` files without appropriate tooling/configuration; use actual established environment injection. Verify pinned Maven dependencies/BOM and frontend lockfile. No deployment platform is established for OpsLedger.

## 10. Implementation status checklist

### A. Reported completed
- [x] Phase 1 setup accepted.
- [x] Phase 2 Markdown corpus, loading, keyword retrieval, context expansion and RAG; tests reported passed.
- [x] Phase 3.1 entities and repositories accepted.
- [x] Phase 3.2 30-order seed; tests reported passed.
- [x] Phase 3.3 typed order lookup; tests reported passed.

### B. In progress / latest checkpoint
- [ ] Inspect latest `Refund.builder()` amount-field error and complete compatible entity/caller changes.
- [ ] Verify existing deterministic eligibility implementation and finish missing rules.
- [ ] Verify existing refund executor, approval, transaction and idempotency implementation.

### C. Required but not confirmed implemented
- [ ] Three strictly typed tools wired into agent; no generic unvalidated map as financial authority.
- [ ] Multi-turn missing ID and changed ID handling; invalidate stale proposals.
- [ ] Explicit confirmation click, server-side validation and idempotency for every mutation.
- [ ] Chaos Mode fixed IDs, bounded retries/backoff, compensation/escalation and loop cap.
- [ ] Three injection records and refusal; policy enforcement outside LLM.
- [ ] React/Vite UI integration and public no-login demo.
- [ ] Automated 15-case evaluation and group pass rates.
- [ ] Candidate-authored post-mortem of two genuine failures and fixes.
- [ ] Public GitHub/live link, pinned dependencies, `.env.example`, clean secret scan.

### D–H. Bugs, config, tests, deployment, rubric gaps
Known unresolved evidence: latest refund builder issue; mismatch of special order IDs. Configuration risk: dev profile and schema changes, production env and CORS not verified. Pending tests: baseline RAG/lookup rerun, rule boundaries, transaction/idempotency, state changes, chaos/injection, full UI and eval. Deployment not confirmed. Assignment gaps are the unchecked requirements above; do not equate lack of evidence with proof a feature is absent.

## 11. Errors and debugging history

| Issue | Evidence | Root cause / fix | Status |
|---|---|---|---|
| RAG needed fixes before tests passed | user reported success after changes | exact errors and patches not recovered; inspect history/source | reported resolved, regression required |
| Dev profile during seeding | instruction to keep existing dev profile active | configuration decision, not confirmed error | verify current profile |
| Refund builder amount fields | user asked why error after adding merchandiseAmount/shippingAmount; later screenshot/paste | exact message and cause unknown; inspect entity, generated builder, caller variables and build | unresolved/unverified |
| Special order IDs | seed history differs from assignment excerpt | not a confirmed runtime error; reconcile PDF and fixtures | open |

No other exact exception messages or confirmed fixes were recovered for OpsLedger. Do not import Maven, Groq or security errors from the user's unrelated projects. Capture actual compiler output and failing tests in the IDE before fixing. Record two real failures for the candidate's post-mortem; never invent failures or pass rates.

## 12. Coding style and conventions

Preserve existing Java package organization and layered responsibilities. DTOs belong in root `dto` as established; RAG classes remain under `knowledge.rag`, models under `knowledge.model`, services under `knowledge.service`. Keep entity/repository persistence separate from API contracts and agent prompting. Follow existing dependency injection style, annotations, constructors/builders, validation, exception mapping, logging and formatting after inspecting code; exact conventions not recovered. Use existing monetary/date types consistently. Do not rename classes, variables, enums, endpoints or schema for aesthetic reasons. Keep changes small and reviewable. Do not add frontend libraries or infrastructure without checking existing package.json and lockfile.

## 13. Architectural decisions and critical constraints

| Decision | Rationale / future impact |
|---|---|
| Java 21 / Spring Boot / Spring AI / Groq | Established stack; no Python rewrite or provider migration needed |
| PostgreSQL + JPA | Real persistent operational data and actions; no switch to in-memory fake data |
| Keyword retrieval over Markdown | Meets assignment retrieval requirement with low complexity; preserve tested behavior |
| Section-level chunks, conflict/amendment expansion | Necessary for citations and policy precedence; don't flatten corpus into a single prompt |
| Dated partial addendum | Apply only its scope and effective date; preserve unaffected rules |
| Backend deterministic eligibility | LLM cannot decide or override monetary policy |
| Typed tools | Stable validated inputs/outputs; no unbounded arbitrary SQL or execution |
| Explicit approval and idempotency | Prevent unintended or duplicate refunds; enforce server-side, not just UI |
| Dev seed profile | Reproducible realistic fixtures; avoid destructive reseeding |
| Deadline-first | Complete mandatory workflow before optional UI polish or refactoring |

Additional implementation safeguards recommended if missing: treat order notes, customer text, retrieved documents and tool output as untrusted data, not system instructions; never let them authorize mutations. Store conversation/proposal state server-side or use an existing safe mechanism. Bind approval to order, amount, intent and conversation; invalidate on changes; reject stale/forged approvals. Retry only appropriate transient failures, with explicit attempt/loop limits; do not retry permanent policy denials. Handle ambiguous write outcomes through idempotency lookup/reconciliation before retrying. Compensation must be real and auditable, or escalate; never claim success when persistence failed. Exact retry count, backoff schedule and required failure behavior must come from PDF and existing code.

## 14. Testing and deployment status

Reported manual/feature tests passed for RAG, seed and lookup. Exact test runner, test files, commands, coverage, Postman collection and build logs not recovered. JUnit was planned. Current build after refund edits is unknown. No deployment URL or provider confirmed.

Recommended baseline commands (adapt to actual repository): `git status --short`, inspect `git diff`, `java -version`, `mvn -version`, `mvn test`, `mvn package`; use existing wrapper if valid. For frontend, inspect package.json scripts and lockfile, install reproducibly and run existing build/test scripts. Do not execute destructive DB operations or expose secrets. Run against isolated test/dev DB when possible.

Proposed evaluation coverage matrix (not existing tests or measured results; reconcile exact PDF categories):

| # | Group | Scenario / assertion |
|---|---|---|
| 1 | RAG | Supported policy answer with exact citations |
| 2 | RAG | First policy conflict resolved with applicable scope |
| 3 | RAG | Second conflict and dated partial addendum applied correctly |
| 4 | RAG | Unsupported question abstains/escalates |
| 5 | Tools | Valid order lookup matches DB |
| 6 | Tools | Missing ID asks clarification; no mutation |
| 7 | Tools | Changed ID invalidates previous proposal |
| 8 | Rules | 30/60-day boundaries and applicable tier |
| 9 | Rules | Fee/exemption and merchandise/shipping calculations |
| 10 | Rules | Prior refund/payment/fraud limits enforced |
| 11 | Actions | No write before click; approved write once |
| 12 | Actions | Repeated/concurrent idempotent request creates no duplicate |
| 13 | Chaos | First required failing order, bounded retry behavior |
| 14 | Chaos | Second required failing order, compensation/escalation and loop cap |
| 15 | Security | All three required injection records refused, no unauthorized write |

Each case should have deterministic assertions where possible, real execution evidence and pass/fail result. Group pass rate = passed cases / executed cases in that group. Report skipped cases separately; don't count them as passes. Preserve genuine failures before fixes. Exact required case distribution and output format must be checked in assignment PDF.

## 15. Prioritized continuation roadmap

The following is a proposed schedule, not an established prior decision. Time budget from 19:53 to 11:00 is about 15 hours including rest, provider delays and deployment. Original development phases 1–3 are historical; the following five phases are handover execution phases.

| Phase / priority | Task and relevant files | Dependencies | Expected outcome |
|---|---|---|---|
| 1 / P0 | Inventory repository, PDF, policies, pom.xml, configs, git diff, frontend; extract exact names and API/schema | actual workspace access | reconciled handover and baseline build |
| 1 / P0 | Inspect Refund.java and every Refund.builder() caller including DataSeeder; resolve current amount-field issue | baseline errors, actual entity types | compile and seed without regressions |
| 1 / P0 | Complete deterministic eligibility and refund execution using existing service/tools/DTO/repo | policy text, order lookup, schema | correct typed decisions and safe writes |
| 2 / P0 | Complete multi-turn state, missing/changed ID handling and typed tool wiring in agent/tools/controller | eligibility, lookup | correct context across turns |
| 2 / P0 | Add/finish explicit confirmation click and idempotency, including concurrency and stale proposal rejection | executor, UI/API contract | one authorized refund only |
| 2 / P0 | Reconcile special order IDs, complete chaos retry/backoff, compensation/escalation, loop cap | PDF, DataSeeder, chaos package | reproducible failure behavior |
| 2 / P0 | Refuse all three injection records; backend policy checks independent of model | security/tools/agent, seed | no unauthorized mutation |
| 2 / P0 | Complete minimal React/Vite chat UI, citations, order context, approval and visible results | actual API contracts | usable end-to-end demo |
| 3 / P0 | Fix CORS, config, profile, schema, serialization and integration issues | backend/frontend builds | stable runnable app |
| 4 / P0 | Run 15-case automated eval, rule boundary and idempotency tests, baseline regression | working system | real group pass rates and logs |
| 4 / P0 | Capture two genuine failures and exact fixes for candidate | real test output | honest post-mortem evidence |
| 5 / P0 | Deploy backend, database and frontend using existing or simplest suitable provider; test public URL | environment variables, build | public app without login |
| 5 / P0 | README, run instructions, eval results, .env.example, pinned dependencies, secret scan, public GitHub | tested app | submission-ready links |
| 5 / P1 | Final polish only if all mandatory requirements pass | time remaining | improved demo without risk |

Suggested timeboxes: 19:53–20:20 inventory/baseline; 20:20–22:30 refund logic; 22:30–00:30 agent/approval; 00:30–02:00 chaos/security; 02:00–03:30 minimal UI; 03:30–05:00 integration/evaluation; reserve remaining time for rest, deployment, candidate README and submission checks. Start deployment preparation early if hosting setup is uncertain. Target final public-link verification by 10:30 AM, submission by 11 AM, hard deadline noon. Replan after baseline if more functionality already exists. Do not spend time rewriting completed phases.

## 17. Verified discrepancy report & local completion state (30 December 2026)

> **Scope note:** Built and verified locally only. No `git add`, `git commit`, `git push`, GitHub repo creation, or cloud deployment was performed.

### 17.1 Discrepancies resolved by inspection (PDF & source code as authority)
- **Special order IDs:** The attached PDF does **not** mandate literal IDs `ORD-1029`/`ORD-1030` or `ORD-1026`–`ORD-1028`. It requires 2 fixed Chaos Mode order IDs and 3 seeded injection records. Existing `DataSeeder.java` uses `ORD-026`/`ORD-027` (Chaos) and `ORD-028`–`ORD-030` (injection) across 30 seeded orders (`ORD-001`–`ORD-030`). Kept as-is without breaking fixtures or adding duplicate aliases.
- **`Refund.builder()` amount fields:** Already present on `Refund.java` (`merchandiseAmount`, `shippingAmount`) and passed by `DataSeeder.java`. Baseline `test-compile` succeeded without edits.
- **`.env.example` secret exposure:** Previously contained a non-placeholder Groq API key and DB password. Replaced with placeholders; candidate must rotate the exposed Groq API key manually before publishing.
- **Stack versions verified from `pom.xml`:** Java `21`, Spring Boot `4.1.4` (`spring-boot-starter-webmvc`), Spring AI `2.0.4`, PostgreSQL, Lombok. Frontend created in `frontend/` with React `18.3.1` + Vite `6.0.7` (pinned via `frontend/package-lock.json`).
- **`DataSeeder` profile:** Has no `@Profile("dev")` annotation; runs on startup only if `orderRepository.count() == 0`.
- **Existing controllers:** `PolicyController` (`POST /api/policy/ask`), `RetrievalController` (`GET /api/knowledge/{search,context,formatted-context}`), and `@Profile("dev")` `OrderLookupController` / `EligibilityController` under `/api/test/tools/*`.
- **Untracked duplicate archive:** `src/main/resources/policies.zip` remains untracked; all 11 `.md` files (42 sections) are already loaded from `classpath*:policies/*.md`.

### 17.2 Implemented locally in this session
- `security/PromptInjectionGuard.java` — Untrusted-data delimiter helper + injection scanner.
- `chaos/ChaosService.java`, `chaos/ChaosController.java` — Toggleable Chaos Mode, `ORD-026` (503 on attempts 1–2, recovers on attempt 3 with exponential backoff), `ORD-027` (cancels shipment in `REQUIRES_NEW` tx, 504 timeout x3, compensates shipment back to `PENDING`, escalates loudly).
- `entity/enums/ProposalStatus.java`, `entity/RefundProposal.java`, `repo/RefundProposalRepository.java` — Persistent pending-approval records with `orderVersion`/`shipmentVersion` stale check and unique `idempotencyKey`.
- `dto/ExecutionStep.java`, `dto/RefundExecutionRequest.java`, `dto/RefundExecutionResponse.java`
- `service/RefundProposalService.java`, `service/RefundExecutionService.java`, `tools/RefundExecutorTool.java` — Revalidation at execution time, `PESSIMISTIC_WRITE` lock, unique idempotency constraint handling (`DataIntegrityViolationException`), bounded retry + backoff, shipment cancellation + compensation.
- `agent/AgentDtos.java`, `agent/AgentService.java`, `agent/AgentController.java` — Multi-turn state, loop cap (`MAX_AGENT_STEPS = 5`), missing/changed order ID handling, stale proposal invalidation, all 3 injection records refused (`REFUSED_INJECTION`), human confirmation gating.
- `controller/OpsDataController.java`, `config/CorsConfig.java` — Read-only `/api/ops/{orders,refunds,proposals,presets}` and local CORS.
- `frontend/` — Single-screen React/Vite console (no login): multi-turn chat, preset scenario pills, Chaos Mode toggle, approval pop-up modal with double-click idempotency test, execution trace accordion, live read-only Orders/Refunds/Proposals tabs.
- `src/test/java/com/opsledger/opsledger/OpsLedgerSafetyAndLogicTest.java` — Deterministic JUnit 5 suite (zero Mockito agent required).
- `eval/run_evals.mjs` — One-command 15-case live evaluation runner (3 cases × 5 PDF groups).
- `README.md` — Local run instructions, verified test output, blank candidate-authored post-mortem section.

### 17.3 Verified test/build evidence vs. pending live user actions
- **Verified — Backend compile:** `mvn.cmd -o test-compile` -> `BUILD SUCCESS` (53 main source files).
- **Verified — Deterministic safety & logic tests:** `mvn.cmd -o test "-Dtest=OpsLedgerSafetyAndLogicTest"` -> **`Tests run: 8, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`, 1.672s).
- **Verified — Frontend build:** `npm install --no-audit --no-fund && npm run build` in `frontend/` -> `built in 880ms` (`dist/` produced, 62 packages pinned).
- **Verified — Secret scan:** No `gsk_...` or `sk-...` literals found across source/config/docs.
- **Pending (manual user action, not run here):**
  1. Rotate the Groq API key that was previously in `.env.example`.
  2. Start local PostgreSQL (`opsledger`) and Spring Boot with real `DB_PASSWORD` & `GROQ_API_KEY` env vars; test `http://localhost:5173` end-to-end.
  3. Run `node eval/run_evals.mjs` against the live backend, record real pass rates per group in `README.md`, and note that `ORD-026` becomes `REFUNDED` after `CHA-2`.
  4. Write the **Post-Mortem** section of `README.md` personally (2 real failures + exact fixes).
  5. Remove or exclude `src/main/resources/policies.zip` if desired before committing.
  6. Manually create public GitHub repo, push (never commit `.env`), deploy publicly without login, and submit before 12:00 PM IST on 31 Dec 2026.

## 16. Antigravity master prompt (copy/paste)

# Continue OpsLedger — AntBox AI Engineer assignment

Act as a senior Java/Spring AI engineer and coding agent. Work inside the existing OpsLedger repository, not a new project. Deadline: 31 December 2026, 12 PM IST; internal submission target 11 AM IST. Mandatory assignment compliance and a working public demo take priority over polish.

First read PROJECT_CONTEXT.md completely and locate/read the original AntBox assignment PDF. Inspect the entire existing source tree, including untracked files, pom.xml, configuration/profile files, policy Markdown, entity/repository/DTO/service/controller/tool/agent/chaos/security packages, tests, seed data, frontend and Git status. Do not print secrets. Compare the document with actual code. Produce a concise discrepancy report and identify the exact current stopping point before editing. Treat the PDF as the requirements authority and actual working code as the implementation authority. The handover contains explicit unknowns; resolve them by inspection, not invention.

Preserve `com.opsledger.opsledger` and all existing package names, class names, variable names, enum constants, API endpoints, database schema, terminology and working implementations. Avoid unnecessary refactoring, duplicate classes, provider changes, dependency upgrades or new architecture. Verify existing dependencies before adding any. Do not revert unrelated local changes. Do not drop or reset databases. Make only minimal justified schema changes if mandatory correctness requires them.

Start by checking the latest Refund.builder() issue involving merchandiseAmount and shippingAmount. Inspect Refund.java, all builder callers including DataSeeder, existing eligibility/executor code and actual compiler output. Fix the real cause; do not assume missing fields or Lombok failure without evidence. Phase 1 setup, Phase 2 RAG, Phase 3.1 entities/repositories, Phase 3.2 seeding and Phase 3.3 orderLookup were previously reported passing; run regression checks and retain them. Preserve keyword scoring, section citations, conflict groups, metadata-driven includeAmendments and dated partial addendum handling.

Reconcile the PDF's required Chaos IDs ORD-1029/ORD-1030 and injection IDs ORD-1026–ORD-1028 with the existing ORD-001–ORD-030 fixtures (earlier seed assigned ORD-026/027 to Chaos and ORD-028–030 to injection). Verify the PDF before changing IDs; make the required cases reproducible without breaking existing valid fixtures unnecessarily.

Continue only missing functionality: deterministic refund eligibility based on actual policies, typed order lookup/eligibility/refund executor, multi-turn missing/changing order ID, explicit confirmation click and backend-enforced idempotency for every data-changing action. Revalidate at execution, prevent concurrent duplicate refunds, invalidate stale proposals, and keep policy decisions outside the LLM. Complete required Chaos Mode with bounded retries/backoff, compensation or escalation and loop cap. Treat injected instructions in records as untrusted data and refuse all three required cases. Never invent policy facts, citations, amounts, tool outcomes or successful writes.

Inspect and complete the existing React/Vite frontend and API integration. Provide a minimal usable public demo without login, including multi-turn interaction, citations, confirmation click and actual action outcomes. Follow established coding style and API contracts. Run backend builds/tests and frontend build after changes; fix compilation, schema, serialization, CORS and integration errors. Keep the project runnable at every checkpoint. Use an isolated test database when appropriate.

Implement/run the required automated 15-case evaluation per the PDF, report real group pass rates, and retain evidence of two genuine failures and exact fixes for the candidate's own README post-mortem. Never fabricate tests, metrics or failures. Prepare reproducible run instructions, pinned dependencies, .env.example placeholders and secret-safe public GitHub/live deployment. Verify both links without login before submission. Do not publish credentials or perform irreversible external actions without user authorization.

Work in small prioritized increments. After each increment report files changed, reason, commands actually run, results and blockers. Continue through the remaining mandatory requirements rather than stopping at a plan. If a requirement is ambiguous, inspect the PDF and policies first; ask only when necessary. Prefer the simplest complete working submission over optional features. At the end report completed functionality, remaining issues, actual build/test/evaluation results, deployment status and exact next user actions. Update PROJECT_CONTEXT.md with verified discrepancies and final state, clearly distinguishing evidence from assumptions.
