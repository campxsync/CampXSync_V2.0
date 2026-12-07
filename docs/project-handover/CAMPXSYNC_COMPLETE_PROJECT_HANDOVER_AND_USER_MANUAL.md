# CampXSync Complete Project Handover, System Inventory & Operational User Manual

| Field | Value |
| --- | --- |
| **Document** | `docs/project-handover/CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md` |
| **Purpose** | Preserve complete project knowledge; enable independent manual operation; establish an accurate whole-project picture |
| **Inspection date** | 2026-12-07 |
| **Inspected branch (this checkout)** | `feature/landing-page-redesign` @ `d7c9cc3f19c624fefc8061a2dcafb4b1a28fb406` |
| **Repository** | `https://github.com/campxsync/CampXSync_V2.0.git` |
| **Working tree at inspection** | Clean (no uncommitted changes observed) |
| **Author of this handover** | Cursor Cloud Agent (repository inspection; documentation-only; no application code changes) |

---

## Evidence classification used throughout

Every status claim in this document uses one of these labels:

| Label | Meaning |
| --- | --- |
| **VERIFIED** | Confirmed by inspecting source/config in this checkout on 2026-12-07 |
| **DOCUMENTED** | Stated in project documentation; not independently re-verified against a live system in this inspection |
| **REPORTED** | Claimed in wave/completion/audit reports with recorded test counts; tests were **not** re-executed in this inspection |
| **CONFLICTING** | Two or more authoritative sources disagree; both are quoted |
| **NOT VERIFIED** | Could not be confirmed from this checkout |
| **UNKNOWN** | Insufficient evidence |
| **BLOCKED** | Explicitly blocked by safety rules or missing prerequisites |
| **OWNER DECISION REQUIRED** | Needs CampXSync owner judgment |

**Non-negotiable inspection rules followed**

1. Repository inspected before writing.
2. No application code redesigned, refactored, or modified for this task.
3. No migrations, seeds, destructive commands, or production operations executed.
4. Production Supabase `ekspahbsbwdpraaqfqui` not contacted.
5. No secrets, passwords, JWTs, service-role keys, or private tokens printed.
6. Implementation status is evidence-based; documentation claims alone are not treated as proof of runtime behavior.

---

## Table of contents

1. [Part A — Project overview](#part-a--project-overview)
2. [Part B — Work completed to date](#part-b--work-completed-to-date)
3. [Part C — Complete screen inventory](#part-c--complete-screen-inventory)
4. [Part D — Login and access management](#part-d--login-and-access-management)
5. [Part E — Manual user manual](#part-e--manual-user-manual)
6. [Part F — Database, environment and infrastructure](#part-f--database-environment-and-infrastructure)
7. [Part G — Testing and quality](#part-g--testing-and-quality)
8. [Part H — Pending work and project roadmap](#part-h--pending-work-and-project-roadmap)
9. [Part I — Operational safety](#part-i--operational-safety)
10. [Part J — Project knowledge preservation](#part-j--project-knowledge-preservation)
11. [Part K — Final verification](#part-k--final-verification)
12. [Appendix — Counts and unresolved items](#appendix--counts-and-unresolved-items)

---

# Part A — Project overview

## 2. What CampXSync is

### 2.1 Plain-language summary

**CampXSync** is a multi-tenant college / higher-education ERP (Enterprise Resource Planning) platform. It is intended to replace fragmented spreadsheets and disconnected departmental tools with one governed system for:

- Institutional onboarding and college administration
- Academic structure (departments, programs, courses, subjects, batches)
- Timetable scheduling with conflict detection
- Faculty attendance capture with immutable ledger locking
- Audited attendance corrections
- Statutory attendance shortage analytics (75% threshold)
- Role-isolated workspaces for Platform Admin, College Admin, Faculty, and Student
- Identity, RBAC, audit trails, and tenant isolation on PostgreSQL Row Level Security (RLS)

### 2.2 Business objectives (DOCUMENTED)

From `README.md`, `docs/trial/TRIAL_GUIDE.md`, `docs/audit/CAMPXSYNC_HANDOVER_DIGEST.md`, and `docs/architecture/JavaBackendIntegration.md`:

1. Provide a secure multi-tenant operating system for colleges.
2. Enforce academic governance (masters, schedules, attendance ledger integrity).
3. Support first-college demonstration / institutional trial of the academic vertical slice.
4. Preserve a path to a full ERP covering HRMS, LMS, Examinations, Finance, and Communications.
5. Keep clients (web, future Android/iOS, partners, AI agents) independent of business rules by routing through a shared API Gateway to Java domain services and Supabase/PostgreSQL.

### 2.3 Problem solved (DOCUMENTED)

- Unverified attendance records and spreadsheet-based shortage calculation
- Missing audit trails for corrections
- Weak multi-tenant isolation in ad-hoc systems
- Fragmented masters (departments, programs, faculty, students, timetable)

### 2.4 Target institutions and users (DOCUMENTED + VERIFIED nav roles)

| Audience | Responsibility |
| --- | --- |
| Higher-education colleges / institutes | Primary customers |
| Platform Administrator | Multi-tenant operator: institutes registry, onboarding, platform audit |
| College Administrator | Institutional operations: departments, faculty, students, timetable, batches, attendance governance, college audit |
| Faculty / HOD / Dean | Teaching schedule, attendance capture, session history |
| Student | Personal attendance view (partial / demo in current UI) |
| Future: Exam controller, Finance officer, HR admin | Deferred modules |

### 2.5 Overall system architecture (AUTHORITATIVE INTENT)

**Mandatory transactional path** (from `AGENTS.md` and `.agent/rules/campxsync-wave-control.md`):

> **UI → shared/versioned API Gateway → Java domain services → Supabase/PostgreSQL**

**Historical reality / transition (CONFLICTING — both true):**

| Era | Path | Evidence |
| --- | --- | --- |
| MVP cloud trial (≈ Oct 2026, Antigravity audit) | Next.js Route Handlers / Server Components → direct PostgreSQL via `frontend/src/lib/db.ts` | `docs/audit/CAMPXSYNC_HANDOVER_DIGEST.md`, `docs/trial/KNOWN_LIMITATIONS.md` §2.5 |
| Waves 0–10 (Java backend integration) | Cut most dashboard/API routes over to API Gateway → Java services → PostgreSQL; **7 residual direct `@/lib/db` consumers remain** | `docs/project-control/PROGRESS.md`, `docs/reports/wave-10/COMPLETION_REPORT.md`, source grep 2026-12-07 |

```mermaid
flowchart TB
  subgraph Clients
    WEB[Next.js App frontend/]
    HOME[Public home / landing<br/>home/ and sites/public-landing/]
    MOB[mobile-app/ — EMPTY stub]
  end

  subgraph Edge
    MW[Next.js middleware.ts<br/>Supabase Auth cookies + role guards]
    NAPI[Next.js API routes<br/>frontend/src/app/api/**]
  end

  subgraph Gateway
    GW[API Gateway :8080<br/>JWT claims, header strip, HMAC]
  end

  subgraph JavaServices
    ADM01[ADM-01 Institute Admin :8081]
    ADM02[ADM-02 College Admin :8082]
    ACD01[ACD-01 Courses :8083]
    ACD02[ACD-02 Curriculum :8084]
    ACD03[ACD-03 Subjects :8085]
    ACD04[ACD-04 Batches :8086]
    ACD05[ACD-05 Timetable :8087]
    ACD06[ACD-06 Attendance :8088]
    ACD07[ACD-07 Calendar :8089]
    ACD08[ACD-08 Resources :8090]
    ACD09[ACD-09 Assessment :8091]
    ACD10[ACD-10 Analytics :8092]
    STU01[STU-01 Student :8093 intended<br/>NO HTTP main() VERIFIED]
  end

  subgraph Data
    SB[(Supabase PostgreSQL<br/>multi-schema + RLS)]
    AUTH[Supabase GoTrue Auth]
  end

  WEB --> MW --> NAPI
  HOME -.->|login link / marketing| WEB
  NAPI -->|preferred path| GW
  NAPI -.->|residual direct SQL| SB
  MW --> AUTH
  GW --> JavaServices
  JavaServices --> SB
  AUTH --> SB
```

### 2.6 Technology stack (VERIFIED from package/POM/source)

| Layer | Technology |
| --- | --- |
| Frontend app | Next.js 15, React 19, TypeScript 5, Tailwind CSS 3, `@supabase/ssr`, `pg` |
| Public landing | Next.js 15 apps in `home/` and `sites/public-landing/` |
| Backend | Java **1.8**, Maven multi-module reactor, JDK built-in HTTP server (not Spring Boot) |
| Gateway | Custom Java reverse proxy in `api-gateway/` |
| Logging | `logger/` (`campx-logger`) |
| Database | Hosted Supabase PostgreSQL (multi-schema); MongoDB abandoned (DEC-01, DOCUMENTED) |
| Auth | Supabase Auth (email/password), cookie sessions |
| Cloud hosting (frontend) | Vercel (`regions: sin1` in `frontend/vercel.json` and root `vercel.json`) |
| Mobile | `mobile-app/` contains only `.gitkeep` — **NOT IMPLEMENTED** |
| Platform Spring libraries | `platform/*` directories exist as empty stubs (VERIFIED empty listings) |

### 2.7 Deployment model (DOCUMENTED + VERIFIED config)

| Surface | Model | Notes |
| --- | --- | --- |
| Frontend (primary ERP UI) | Vercel serverless / Next.js | Alias historically documented as `https://frontend-murex-one-58.vercel.app` — **live reachability NOT VERIFIED this session** |
| Public landing | Separate Next apps; Cloudflare build notes in recent commits on this branch | See git history for landing redesign |
| Java services + Gateway | Local/on-prem style; intended behind Gateway | **Not** part of the historical Vercel trial path |
| Database | Supabase hosted Postgres | See §13 for refs and safety |

### 2.8 External dependencies and integrations

| Dependency | Role | Status |
| --- | --- | --- |
| Supabase Auth | Login, sessions, recovery | VERIFIED in frontend source |
| Supabase PostgreSQL | System of record | VERIFIED connection helpers |
| Vercel | Frontend hosting | DOCUMENTED + vercel.json VERIFIED |
| Intelligence Layer / Shared Services engines | Consume outbox events | Contracted in wave reports; **live delivery NOT VERIFIED** |
| Kafka / Redis | Data & integration layer | Explicitly deferred (`JavaBackendIntegration.md`) |
| Payment gateways, biometrics, video classrooms | Module-specific | Deferred / PLANNED |

---

## 3. Complete module inventory

Canonical catalogue primarily from `docs/audit/CAMPXSYNC_HANDOVER_DIGEST.md` and `docs/audit/CAMPXSYNC_FEATURE_INVENTORY.md` (63 modules). Status column reconciles **Oct 2026 Antigravity audit** with **Waves 0–10 Java work** and **2026-12-07 source inspection**.

| Module ID | Module name | Intended scope | Implemented scope (evidence-based) | Status | Pending work | Dependencies |
| --- | --- | --- | --- | --- | --- | --- |
| ACD-01 | Course Management | Course catalog, offerings, lifecycle | Java service + Postgres repo; FE departments UI historically; gateway routes | PARTIALLY IMPLEMENTED / REPORTED live on empty | Live E2E on authorized DB; FE course-specific UI gap check | ADM-02, IAM, RLS |
| ACD-02 | Curriculum Structure | Credit/prerequisite DAG | Java in-memory service exists | PARTIALLY IMPLEMENTED (in-memory only) | Postgres persistence, FE UI | ACD-01, ACD-03 |
| ACD-03 | Subject Master | Authoritative subjects | Java service + gateway; FE uses subjects via batches | PARTIAL — FE dedicated CRUD omitted | Subject CRUD UI | ACD-01 |
| ACD-04 | Academic Batches | Cohorts, sections, roster binding | Java Postgres assignment + FE `/college/batches` via gateway | IMPLEMENTED — REPORTED live; FE cutover VERIFIED | Split/merge workflows | STU-01, ACD-03 |
| ACD-05 | Timetable Scheduling | Conflict-free weekly grid | Java Postgres + GiST; FE college/faculty timetable | IMPLEMENTED — REPORTED live; residual FE direct SQL on college timetable page VERIFIED | Cutover college timetable page; calendar holiday exclusion | ACD-04, ACD-07, HRM-01 |
| ACD-06 | Attendance & Corrections | Sessions, marking, lock, audited corrections | Java Postgres + FE faculty/college attendance; gateway proxies VERIFIED | IMPLEMENTED — REPORTED live | Residual report route still direct SQL | ACD-05, STU-01, AUD |
| ACD-07 | Academic Calendar | Terms, holidays, events | Java service (main exists); FE deferred | PARTIALLY IMPLEMENTED (service) / UI NOT STARTED | FE + timetable integration | CFG |
| ACD-08 | Learning Resources | Resource library | Java service; schema DOCUMENTED in `lms` | PARTIALLY IMPLEMENTED (service/in-memory likely) | Postgres + Storage + FE | LMS |
| ACD-09 | Assessment Mapping | CO/PO / Bloom mapping | Java service | PARTIALLY IMPLEMENTED (service) | Persistence + FE | OBE schema |
| ACD-10 | Reporting & Analytics | Dashboards, shortage, export | Java analytics Postgres; dashboards cut over REPORTED | IMPLEMENTED — REPORTED live; CSV report route still direct SQL VERIFIED | Export cutover | ACD-06 |
| ADM-01 / IADM | Institute Admin (Platform) | Tenants, onboarding, role templates, prefs | Large Java service + FE platform screens + onboard API | PARTIALLY–MOSTLY IMPLEMENTED | Role template UI; dry-run vs live onboard | IAM, plat schema |
| ADM-02 / CADM | College Admin | Profile, depts, programs, audit, settings | Java service + FE college screens | PARTIALLY–MOSTLY IMPLEMENTED | Live E2E; governance docs | ADM-01, IAM |
| STU-01 | Student Master | Identity, enrollment, roster | Domain/repos/controller exist; **no HTTP `main()` Application VERIFIED**; FE roster via gateway | PARTIALLY IMPLEMENTED — **HTTP server gap** | Runnable server + wire to 8093 | core.persons, IAM |
| STU-02 | Student Self-Service | Interactive student portal | `/student` page exists; uses `@/lib/db` | PARTIAL / demo | Real interactive portal | STU-01, ACD-06 |
| IAM-01 | Identity / RBAC | Auth, roles, preferences | Supabase Auth + resolve-role + middleware VERIFIED | IMPLEMENTED with residual direct SQL for role resolve | JWT claim hook reliability | Supabase |
| AUD-01 | Audit Trail | events, change_log | Partitioned tables DOCUMENTED; FE college audit via gateway; platform audit still direct SQL VERIFIED | PARTIAL | Platform audit cutover; partition cron | sys/outbox |
| HRM-01 | Employee Info Master | Faculty roster | FE faculty pages + API; direct SQL VERIFIED | PARTIAL | Faculty Java service (stub empty) | core.persons |
| HRM-02..09 | Leave, biometrics, payroll, ATS, etc. | Full HRMS | Schemas DOCUMENTED; no FE/API product UI | NOT STARTED (product) | Full delivery | HRM-01 |
| LMS-01..10 | Learning Management | Delivery, content, assignments, OBE | Schemas DOCUMENTED; ACD-08 overlaps | NOT STARTED (product UI) | Full delivery | ACD |
| EXM-01..09 | Examination | Registration through gazette | Schemas DOCUMENTED; `examination-service/` empty stub VERIFIED | NOT STARTED | Full delivery | ACD, STU |
| FIN-01..10 | Finance & Accounts | Fees, payments, GL | Schemas DOCUMENTED | NOT STARTED | Full delivery | STU |
| CAM-01 | Communications | Announcements | **ABSENT / SOURCE GAP** (DOCUMENTED DEC-07) | ABSENT | Spec + implementation | — |
| CFG-01 | Configuration & Sequences | Settings, sequences | Schema + historical FE tabs DOCUMENTED | PARTIAL | Confirm FE exposure | — |
| SYS-01 | Outbox Engine | `sys.outbox_events` | Used by Java services REPORTED | IMPLEMENTED (write path REPORTED) | Outbox relay / Intelligence Layer consumer | — |
| WF-01 | Workflow Engine | Approvals | Schema DOCUMENTED | NOT STARTED (product) | Delivery | — |
| DOC-01 | Governance Documents | Versioned docs | Schema DOCUMENTED | NOT STARTED / PARTIAL in ADM-02 | Delivery | — |
| PAY/TAX/BUD/RPT | Payroll, tax, budget, marts | Supporting finance | Schemas DOCUMENTED | NOT STARTED | Delivery | FIN |
| Shared Services / Intelligence | Audit, notification, context engines | Cross-cutting | Contracts REPORTED; deployable engines NOT VERIFIED | NOT STARTED / PENDING | Real endpoint | Outbox |
| Notification / Identity / Faculty / AI Java stubs | Future services | Placeholder dirs | `.gitkeep` only VERIFIED | NOT STARTED | Implementation | — |
| Mobile app | Android/iOS clients | Client independence requirement | Empty VERIFIED | NOT STARTED | Mobile clients | Gateway APIs |

**Minimum investigation coverage:** ACD, IADM/ADM-01, CADM/ADM-02, STU, HRMS, Examination, Finance, Communication, LMS, Shared Services, RBAC/IAM, Administrative supporting modules — all included above.

---

# Part B — Work completed to date

## 4. Complete implementation inventory

### 4.1 Frontend development

| Item | Detail |
| --- | --- |
| Required | Role-isolated ERP UI + public landing + auth |
| Developed | Next.js app under `frontend/`; public apps `home/`, `sites/public-landing/`; landing redesign commits on current branch |
| Source | `frontend/src/**`, `home/src/**`, `sites/public-landing/src/**` |
| Dependencies | Node ≥20, Supabase public env, optional `API_GATEWAY_URL`, DB env for residual direct SQL |
| How it works | App Router pages + middleware auth; many mutations/reads proxy to Gateway; some still use `@/lib/db` |
| How to test | `cd frontend && npm install && npm run dev`; scripts under `scripts/verify_*.mjs` (need env) |
| Status | MVP vertical slice present; Wave 10 cutovers REPORTED; residual direct SQL VERIFIED |
| Pending | Residual cutovers; student interactivity; module UIs for deferred domains |

**Work outside Cursor (DOCUMENTED):** Large Antigravity (Google) MVP delivery, staging trial pack, Oct 19 audit pack, login hardening scripts, Vercel trial deployment — primarily on `ReviewBranch`.

### 4.2 Backend / Java services / API Gateway

| Component | Path | Port (VERIFIED from source) | Runnable `main()` | Persistence notes |
| --- | --- | --- | --- | --- |
| API Gateway | `api-gateway/` | 8080 | Yes (`ApiGatewayApplication`) | N/A (proxy) |
| Institute Admin | `services/institute-admin-service/` | 8081 | Yes | Postgres + in-memory |
| College Admin | `services/college-admin-service/` | 8082 | Yes | Postgres + in-memory |
| Course Mgmt | `services/course-management-service/` | 8083 | Yes | Postgres + in-memory |
| Curriculum | `services/curriculum-service/` | 8084 | Yes | Primarily in-memory historically |
| Subject Mgmt | `services/subject-management-service/` | 8085 | Yes | Mixed / historically Mongo notes in docs |
| Batch Mgmt | `services/batch-management-service/` | 8086 | Yes | Postgres assignments REPORTED |
| Timetable | `services/timetable-management-service/` | 8087 | Yes | Postgres + GiST REPORTED |
| Attendance | `services/attendance-service/` | 8088 | Yes | Postgres REPORTED |
| Academic Calendar | `services/academic-calendar-service/` | 8089 | Yes | Historically in-memory |
| Learning Resources | `services/learning-resource-service/` | 8090 | Yes | Historically in-memory |
| Assessment Mapping | `services/assessment-mapping-service/` | 8091 | Yes | Historically in-memory |
| Analytics | `services/analytics-service/` | 8092 | Yes | Postgres dashboards REPORTED |
| Student | `services/student-service/` | **8093 intended in GatewayConfig** | **NO `main()` / HTTP server found (VERIFIED)** | Repos/controller exist; **cannot start as process without entrypoint** |
| Stubs | `ai-service`, `examination-service`, `faculty-service`, `identity-service`, `notification-service` | — | No | `.gitkeep` only |

**CONFLICTING:** Some wave reports cite attendance on 8086 / analytics on 8088 / student on 8085. **Authoritative for this handover:** `GatewayConfig.java` + each `*Application.java` `DEFAULT_PORT`.

Parent reactor: root `pom.xml` modules include logger, listed services above (except empty stubs), and `api-gateway`.

### 4.3 Database architecture / Supabase / PostgreSQL

| Item | Detail |
| --- | --- |
| Required | Multi-schema ERP DB with RLS, partitions, seeds |
| Developed | 20 schemas / 458 tables **DOCUMENTED** from staging introspection Oct 2026; migrations in `database/migrations/`; seeds in `database/seed-data/` |
| Bootstrap scripts | Docs reference `Documentation/DatabaseDesign/Supabase/Scripts_V3.0/` — **NOT PRESENT in this checkout (VERIFIED missing)** |
| Applied migrations | **NOT VERIFIED against any live DB this session**. Docs claim staging/dev applications historically |
| Pending | Confirm applied set on authorized non-prod; production migrations blocked |

### 4.4 RBAC / Auth / RLS

| Area | Status |
| --- | --- |
| Supabase email/password login | VERIFIED (`login/page.tsx`) |
| Middleware role guards | VERIFIED (`middleware.ts`) |
| Server role resolution via SQL | VERIFIED (`resolve-role.ts` uses `@/lib/db`) |
| Test session cookie | Allowed only when `ENABLE_TEST_SESSION=true` and not production (VERIFIED `test-session-gate.ts`) |
| Gateway JWT claim → identity headers + strip client headers | REPORTED / code present |
| Downstream HMAC | REPORTED |
| `campx_app_server` NOBYPASSRLS | REPORTED on dev ref `azulbaxszsqxymqmlwfe` |
| FORCE RLS / least privilege on all tables | Historical CRITICAL risk on staging owner role; G1 remediation REPORTED on development ref — **current state NOT VERIFIED live** |

### 4.5 Logging / exception handling

- `logger/` CampX logger with audit helpers — VERIFIED module in reactor
- RFC 7807 problem details used in gateway/services — DOCUMENTED/REPORTED
- Frontend API unauthorized responses use problem+json style in middleware — VERIFIED

### 4.6 Integrations / Intelligence Layer

- Outbox events written in same transaction — REPORTED in Waves 4–9
- Live Intelligence Layer delivery — PENDING / NOT VERIFIED

### 4.7 Deployment / environment / tests / docs

- Vercel env names documented in `docs/trial/VERCEL_ENV.md`
- Many verification scripts in `scripts/`
- Extensive docs under `docs/` (audit, mvp, trial, reports wave-0..10, architecture)
- Automated test re-execution this session: **not run** (documentation task; results below are REPORTED only)

### 4.8 Work completed outside Cursor (DOCUMENTED)

| Stream | Tool / actor | Highlights |
| --- | --- | --- |
| MVP Phases / Trial pack | Antigravity | Frontend MVP, staging seeds, Vercel trial, Playwright scripts, Oct 19 audit pack |
| Waves 0–10 | Antigravity under wave control | Java persistence, gateway cutovers, G1 role, live tests on `azulbaxszsqxymqmlwfe` |
| Landing redesign | Cursor / PR #7 / this branch | Public landing restyle / college-record home |
| Login hardening | Scripts + FE auth fixes | Independent accounts, password recovery PKCE, role resolve |

---

## 5. Architecture and technical decisions

### 5.1 Established decisions (do not reinvent)

1. **Java owns business logic**; clients call shared Gateway APIs (`JavaBackendIntegration.md`).
2. **One shared API Gateway** for web, future mobile, partners, AI agents.
3. **Supabase PostgreSQL is the database** (MongoDB abandoned).
4. **Kafka/Redis deferred**.
5. **Student is a separate core module** (STU).
6. **Tenant isolation, authorization, production safety mandatory**.
7. **Transactional path:** UI → Gateway → Java → PostgreSQL (`AGENTS.md`).
8. **Intelligence Layer must not bypass** authz, Java rules, tenant isolation, or Postgres as SoT.
9. **Wave 11 production cutover halted** until explicit authorization (`PROGRESS.md`, `NEXT_ANTIGRAVITY_TASK.md`).

### 5.2 Frontend ↔ backend communication

1. Browser hits Next.js pages/API routes.
2. Preferred: Next.js API route proxies to `API_GATEWAY_URL` (default `http://localhost:8080`) with session-derived headers.
3. Residual: some routes/pages call PostgreSQL via `frontend/src/lib/db.ts` (see inventory).
4. Auth session: Supabase cookies via `@supabase/ssr`.

### 5.3 API Gateway responsibilities (from `GatewayConfig` / docs)

- Longest-prefix route table to services 8081–8093
- Correlation / tracing headers
- JWT claim extraction; strip spoofable identity headers
- HMAC signing for downstream (REPORTED)
- RFC 7807 error handling
- Health/routes introspection (DOCUMENTED)

### 5.4 Auth flow (VERIFIED + DOCUMENTED)

```mermaid
sequenceDiagram
  participant U as User
  participant L as /login
  participant SA as Supabase Auth
  participant MW as middleware.ts
  participant RR as resolve-role.ts
  participant DB as PostgreSQL
  participant UI as Role dashboard

  U->>L: email + password
  L->>SA: signInWithPassword
  SA-->>L: session cookies
  L->>UI: redirect returnTo or /
  MW->>SA: getUser from cookies
  alt JWT has app_metadata.role
    MW->>MW: Edge role prefix guards
  else role claim missing
    MW->>UI: allow; Server Component resolves role
    UI->>RR: resolveUserRole
    RR->>DB: direct SQL profiles/roles/tenants
  end
```

### 5.5 Authorization and RLS

- App role `authenticated` + JWT claims for RLS helpers (DOCUMENTED)
- Server pool historically used table-owner credentials → RLS bypass risk (CRITICAL finding Oct 19)
- G1 introduced `campx_app_server` (REPORTED on development ref)
- Frontend residual SQL still depends on configured `SUPABASE_USER` — **must not be production; least-privilege preferred**

### 5.6 Client independence / mobile

- Gateway route catalogue is the shared contract (`docs/api/API_GATEWAY_ROUTES.md`)
- `mobile-app/` empty — Android/iOS compatibility is architectural requirement, not implemented product

### 5.7 File/document storage

- Institutional documents / LMS binaries: deferred; Supabase Storage integration NOT VERIFIED as implemented

### 5.8 Inter-service communication

- Synchronous HTTP via Gateway
- Asynchronous: `sys.outbox_events` (relay consumer deferred/pending)


# Part C — Complete screen inventory

## 6. All designed and implemented screens

### 6.1 Application surfaces discovered (VERIFIED)

| App | Path | Purpose | Start script |
| --- | --- | --- | --- |
| ERP Web | `frontend/` | Authenticated product UI | `npm run dev` (Next default port **3000**) |
| Home | `home/` | Public/marketing home + `/login` page | `npm run dev` |
| Public landing | `sites/public-landing/` | Public landing + `/login` + robots/sitemap | `npm run dev` |
| Mobile | `mobile-app/` | Placeholder | N/A |

**Base URLs**

| Context | URL | Evidence |
| --- | --- | --- |
| Local ERP | `http://localhost:3000` | Next default; `frontend/.env.example` `NEXT_PUBLIC_APP_URL` |
| Documented Vercel alias | `https://frontend-murex-one-58.vercel.app` | `docs/trial/TRIAL_GUIDE.md` — **live status NOT VERIFIED 2026-12-07** |
| Documented preview | `https://frontend-n34dbtn83-camp-xs-ync.vercel.app` | Same — **NOT VERIFIED** |

### 6.2 ERP screen inventory (`frontend/`)

| Module | Screen name | Description | Route | Source file | Main components | Roles (middleware / nav) | Permissions | Backend API | Status | Dependencies |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Public | Landing / home | Public first page; unauthenticated allowed | `/` | `frontend/src/app/page.tsx` | landing components | Public; authed users redirected by role when JWT role present | — | — | VERIFIED route | Middleware |
| IAM | Login | Email/password + staging account email selectors | `/login` | `frontend/src/app/(auth)/login/page.tsx` | Input, Button, Supabase client | Public | — | Supabase Auth | VERIFIED | Supabase URL/anon |
| IAM | Reset password | Recovery flow | `/reset-password` | `frontend/src/app/(auth)/reset-password/page.tsx` | Auth UI | Public | — | Supabase Auth | VERIFIED | Auth callback |
| IAM | Auth callback | PKCE / code exchange | `/auth/callback` | `frontend/src/app/auth/callback/route.ts` | Route handler | Public | — | Supabase | VERIFIED | — |
| IAM | Access denied | Forbidden / inactive / no profile / suspended | `/access-denied` | `frontend/src/app/access-denied/page.tsx` | Static reasons | Authenticated or redirected | — | — | VERIFIED | Middleware |
| ADM-01 | Platform dashboard | Platform KPIs | `/platform` | `frontend/src/app/(dashboard)/platform/page.tsx` | Dashboard shell | `platform_admin` / SUPER_ADMIN / PLATFORM_ADMIN | Platform | Gateway analytics + preferences (cutover REPORTED) | Implemented (cutover REPORTED) | Gateway :8080, ACD-10, ADM-01 |
| ADM-01 | Institutes registry | Tenant list/filter | `/platform/institutes` | `.../platform/institutes/page.tsx` | Institutes UI | platform_admin | Platform | Gateway analytics dashboard | Implemented REPORTED | Gateway |
| ADM-01 | Onboard institute | 5-step wizard | `/platform/institutes/new` | `.../institutes/new/page.tsx` + `onboarding-wizard.tsx` | Wizard | platform_admin | Platform onboard | `POST /api/platform/onboard-tenant` → Gateway `/api/v1/admin/onboard-tenant` | Implemented; dry-run default DOCUMENTED | ADM-01, DB |
| ADM-01 | Platform audit | Platform audit ledger | `/platform/audit` | `.../platform/audit/page.tsx` | Audit table | platform_admin | Platform audit | **Direct `@/lib/db` VERIFIED** | Partial cutover pending | DB |
| ADM-02 | College dashboard | College KPIs / trends | `/college` | `.../college/page.tsx` | Charts | college_admin family | College | `/api/college/dashboard` → Gateway analytics | Implemented REPORTED | ACD-10 |
| ADM-02 / ACD | Departments & programs | Masters management | `/college/departments` | `.../college/departments/page.tsx` | Managers | college_admin | College write | Gateway college-admin depts/programs | Implemented REPORTED | ADM-02 |
| HRM-01 | Faculty roster | Faculty list/appointments | `/college/faculty` | `.../college/faculty/page.tsx` | Roster | college_admin | Faculty | `/api/college/faculty` **direct SQL VERIFIED** | Partial | DB `hrm.employees` |
| STU-01 | Student roster | Enrollment / roster | `/college/students` | `.../college/students/page.tsx` | Roster | college_admin | Students | Gateway `/api/v1/students` via API routes | Implemented REPORTED; **depends on student HTTP server gap** | STU-01 service |
| ACD-05 | College timetable | Weekly grid | `/college/timetable` | `.../college/timetable/page.tsx` | Grid | college_admin | Timetable | **Page uses `@/lib/db` VERIFIED**; entries API gateway-backed | Partial dual path | DB + Gateway |
| ACD-04 / ACD-03 | Batches & subjects | Batches management | `/college/batches` | `.../college/batches/page.tsx` | Batch UI | college_admin | Batches | Gateway batches + subjects VERIFIED | Implemented cutover VERIFIED | ACD-04/03 |
| ACD-06 / ACD-10 | College attendance | Sessions, shortage, corrections UI | `/college/attendance` | `.../college/attendance/page.tsx` | attendance-manager | college_admin | Attendance admin | Gateway sessions/corrections; report route direct SQL | Mostly gateway; report residual | ACD-06/10 |
| AUD | College audit log | Tenant audit | `/college/audit` | `.../college/audit/page.tsx` | Audit UI | college_admin | Audit read | Gateway college-admin audit-logs REPORTED | Implemented REPORTED | ADM-02 |
| ACD-06 | Faculty today | Faculty home schedule | `/faculty` | `.../faculty/page.tsx` | Dashboard | faculty/HOD/Dean (+ college_admin allowed by middleware to /faculty) | Faculty | `/api/faculty/dashboard` → Gateway | Implemented REPORTED | ACD-10 |
| ACD-06 | Take attendance | Roster marking | `/faculty/attendance` | `.../faculty/attendance/page.tsx` | attendance-sheet | faculty (+ college_admin) | Attendance write | Gateway analytics/students/sessions REPORTED | Implemented REPORTED | ACD-05/06, STU |
| ACD-06 | My sessions | Session archive | `/faculty/sessions` | `.../faculty/sessions/page.tsx` | Session list | faculty | Attendance read | Gateway attendance sessions | Implemented REPORTED | ACD-06 |
| ACD-05 | My timetable | Faculty timetable | `/faculty/timetable` | `.../faculty/timetable/page.tsx` | Timetable | faculty | Timetable read | Gateway analytics | Implemented REPORTED | ACD-10 |
| STU-02 | Student attendance | Student self view | `/student` | `.../student/page.tsx` | Demo cards | student | Student read | **Direct `@/lib/db` VERIFIED** | Partial / demo | DB |

### 6.3 Next.js API routes (VERIFIED file list)

| Route | Source | Backend target | Notes |
| --- | --- | --- | --- |
| `/api/auth/test-session` | `frontend/src/app/api/auth/test-session/route.ts` | Local cookie | Gated by `ENABLE_TEST_SESSION` |
| `/api/user/preferences` | `.../user/preferences/route.ts` | Gateway `/api/v1/user/preferences` | Cut over |
| `/api/platform/onboard-tenant` | `.../platform/onboard-tenant/route.ts` | Gateway `/api/v1/admin/onboard-tenant` | Cut over |
| `/api/college/dashboard` | `.../college/dashboard/route.ts` | Gateway analytics | Cut over |
| `/api/faculty/dashboard` | `.../faculty/dashboard/route.ts` | Gateway analytics | Cut over |
| `/api/college/departments` | `.../college/departments/route.ts` | Gateway college-admin | Cut over |
| `/api/college/programs` | `.../college/programs/route.ts` | Gateway college-admin | Cut over |
| `/api/college/students` | `.../college/students/route.ts` | Gateway `/api/v1/students` | Cut over; needs STU server |
| `/api/college/students/assign-batch` | `.../assign-batch/route.ts` | Gateway batches students | Cut over |
| `/api/college/timetable/entries` | `.../timetable/entries/route.ts` | Gateway timetables | Cut over |
| `/api/college/attendance/sessions` | `.../attendance/sessions/route.ts` | Gateway attendance | Cut over |
| `/api/college/attendance/records` | `.../attendance/records/route.ts` | Gateway attendance | Cut over |
| `/api/college/attendance/corrections` | `.../attendance/corrections/route.ts` | Gateway attendance | Cut over |
| `/api/college/attendance/report` | `.../attendance/report/route.ts` | **Direct SQL** | Residual |
| `/api/college/faculty` | `.../college/faculty/route.ts` | **Direct SQL** | Residual |

### 6.4 Public app screens

| App | Screen | Route | Source | Status |
| --- | --- | --- | --- | --- |
| `home/` | Home | `/` | `home/src/app/page.tsx` | VERIFIED present (`output: 'export'` static) |
| `home/` | Login page | `/login` | `home/src/app/login/page.tsx` | **Placeholder only** — sign-in is **not** hosted here; use ERP `frontend` `/login` |
| `home/` | robots / sitemap | `/robots.txt`, `/sitemap.xml` | `home/src/app/robots.ts`, `sitemap.ts` | Present |
| `sites/public-landing/` | Landing | `/` | `sites/public-landing/src/app/page.tsx` | VERIFIED; reuses `frontend` landing via webpack alias; recent redesign branch |
| `sites/public-landing/` | Login | `/login` | `sites/public-landing/src/app/login/page.tsx` | **Placeholder only** — not ERP Supabase auth |
| `sites/public-landing/` | Not found / robots / sitemap | 404, `/robots.txt`, `/sitemap.xml` | respective app files | Present |
| `frontend/` | Global error / 404 | (error boundary / not-found) | `frontend/src/app/error.tsx`, `not-found.tsx` | Present |
| `frontend/` landing anchors | In-page sections | `#foundation`, `#capabilities`, `#personas`, `#impact`, `#walkthrough` | `frontend/src/components/landing/campx-landing-page.tsx` | Marketing composition only |

**Naming note:** Source/docs use **ADM-01 / ADM-02** (and ADM-Platform / ADM-College). Literal codes **IADM / CADM** were **not found** in repository source; treat them as informal aliases for Institute/College admin only.

### 6.5 Screens designed but not product-complete / placeholders

| Item | Status |
| --- | --- |
| Role template management UI (ADM01-05) | Backend endpoints DONE-LOCAL; **UI NOT STARTED** (`docs/mvp/02-backlog.md`) |
| EXM / FIN / LMS / full HRMS screens | Not in `frontend/src/app` routes — NOT STARTED |
| Mobile screens | NOT STARTED |
| Legacy Vite `frontend-web` journeys mentioned in old handover | **Path not present in this checkout** — historical only |

---

## 7. Screen navigation and paths

### 7.1 Navigation source of truth

`frontend/src/lib/nav-config.ts` (VERIFIED):

```mermaid
flowchart LR
  subgraph Platform
    P1[/platform]
    P2[/platform/institutes]
    P3[/platform/institutes/new]
    P4[/platform/audit]
  end
  subgraph College
    C1[/college]
    C2[/college/departments]
    C3[/college/faculty]
    C4[/college/students]
    C5[/college/timetable]
    C6[/college/batches]
    C7[/college/attendance]
    C8[/college/audit]
  end
  subgraph Faculty
    F1[/faculty]
    F2[/faculty/attendance]
    F3[/faculty/sessions]
    F4[/faculty/timetable]
  end
  subgraph Student
    S1[/student]
  end
```

**Platform Admin**

- Dashboard → `/platform`
  - Institutes & Tenancies → `/platform/institutes`
  - Onboard Institute → `/platform/institutes/new`
  - Platform Audit → `/platform/audit`

**College Admin**

- Dashboard → `/college`
  - Departments & Programs → `/college/departments`
  - Faculty Roster → `/college/faculty`
  - Student Roster → `/college/students`
  - Timetable → `/college/timetable`
  - Batches & Subjects → `/college/batches`
  - Attendance → `/college/attendance`
  - Audit Log → `/college/audit`

**Faculty**

- Today → `/faculty`
  - Take Attendance → `/faculty/attendance`
  - My Sessions → `/faculty/sessions`
  - My Timetable → `/faculty/timetable`

**Student**

- My Attendance → `/student`

### 7.2 Auth and direct-access rules (VERIFIED `middleware.ts`)

| Path pattern | Auth required | Notes |
| --- | --- | --- |
| `/login`, `/reset-password`, `/auth/callback`, `/access-denied`, `/api/auth/**` | No | Public |
| `/` | No for anonymous; role redirect if JWT role present | Public landing allowed |
| `/platform/**` | Yes | platform roles only when role claim present |
| `/college/**` | Yes | college admin family |
| `/faculty/**` | Yes | faculty family **or** college admin |
| `/student/**` | Yes | student only |
| `/api/**` (non-auth) | Yes | 401 JSON if unauthenticated |
| Inactive membership / no profile / suspended tenant | Blocked | Redirect `/access-denied?reason=...` |

If JWT lacks `app_metadata.role`, Edge prefix guards are skipped and Server Components must resolve role via SQL — DOCUMENTED behavior in middleware comments.

---

## 8. Screen visual reference

### 8.1 Screenshot locations (VERIFIED file listing)

**Trial / visual QA screenshots:** `docs/trial/screenshots/`

Examples (associate by filename):

| Screenshot prefix | Associated screen |
| --- | --- |
| `01_login_*` | `/login` |
| `02_platform_dashboard_*` | `/platform` |
| `03_platform_institutes_*` | `/platform/institutes` |
| `04_platform_onboarding_wizard_*` | `/platform/institutes/new` |
| `05_college_dashboard_*` | `/college` |
| `06_college_faculty_*` | `/college/faculty` |
| `07_college_timetable_*` | `/college/timetable` |
| `09_faculty_home_*` | `/faculty` |
| `10_faculty_attendance_sheet_*` | `/faculty/attendance` |
| `11_preferences_modal_*` | Preferences modal (shell) |
| `12_not_found_*` | 404 |
| `13_access_denied_forbidden_*` | `/access-denied` |
| `14_access_denied_no_profile_*` | `/access-denied?reason=no_profile` |

**Testing screenshots:** `docs/testing/screenshots/` (includes `deployed/`, `phase9/`, `phase10/`, `adm02/`).

**Public image asset:** `frontend/public/images/campus.jpg`

### 8.2 Missing visual documentation

| Screen | Visual docs |
| --- | --- |
| `/college/students`, `/college/batches`, `/college/attendance`, `/college/audit`, `/college/departments` | Not obviously paired in `01_`–`14_` trial set — **MISSING or elsewhere under testing/** |
| `/faculty/sessions`, `/faculty/timetable` | Not in trial prefix list above |
| `/student` | Not in trial prefix list |
| `/platform/audit` | Not in trial prefix list |
| Public landing redesign on current branch | Separate from Oct trial pack — **newer screenshots NOT VERIFIED in repo** |

No replacement designs were generated for this handover.

---

# Part D — Login and access management

## 9. Login information for each application and role

### 9.1 Login entry points (VERIFIED)

| Application | Login URL (local) | Mechanism |
| --- | --- | --- |
| ERP Web | `http://localhost:3000/login` | Supabase `signInWithPassword` |
| ERP Web (deployed, documented) | `https://frontend-murex-one-58.vercel.app/login` | Same — live NOT VERIFIED |
| Password reset | `/reset-password` + `/auth/callback` | Supabase recovery / PKCE |
| Home app | `http://localhost:3000/login` when running `home/` | Separate Next app — confirm port if concurrent |
| Public landing | `/login` in `sites/public-landing` | Marketing entry |
| Test session API | `/api/auth/test-session` | Dev/preview only if `ENABLE_TEST_SESSION=true` |

### 9.2 Staging / demo account email selectors (VERIFIED in login UI — **passwords NOT printed**)

Login page staging account buttons set emails only and **clear the password field**:

| Role button | Email filled (VERIFIED) | Highlight bug / inconsistency |
| --- | --- | --- |
| Platform | `platformadmin.campx@gmail.com` | — |
| College Admin | `campxsync@gmail.com` | — |
| Faculty | sets `faculty.campx@gmail.com` | Button highlight checks `prof.p5.616747@institution.edu` — **CONFLICTING UI state (VERIFIED bug)** |

Historical trial guide also mentions (DOCUMENTED; may be outdated vs current login selectors):

- `operator@campxsync.com` (platform)
- `faculty.dit@campxsync.com`
- `student.dit@campxsync.com`

Treat email lists as **account references only**. Passwords must be retrieved from the approved secret store.

### 9.3 Role-wise login matrix

| Application | Role | Login URL | Test account reference | Credential retrieval | Status |
| --- | --- | --- | --- | --- | --- |
| ERP | Platform Admin | `/login` | `platformadmin.campx@gmail.com` (UI) / historically `operator@campxsync.com` | Vercel/project secrets; env `CAMPX_STAGING_TEST_PASSWORD` name documented for college admin suites — **values in Vercel Project Settings / owner secret store only** | Accounts DOCUMENTED; password verification **NOT re-tested this session** |
| ERP | College Admin | `/login` | `campxsync@gmail.com` | Same secure store / `CAMPX_STAGING_TEST_PASSWORD` (name only) | DOCUMENTED |
| ERP | Faculty | `/login` | `faculty.campx@gmail.com` (UI) | Owner secret store / staging Auth users | DOCUMENTED; UI inconsistency noted |
| ERP | Student | `/login` | historically `student.dit@campxsync.com` | Owner secret store | DOCUMENTED; selector button **not** on current login UI |
| ERP | Test impersonation | `/api/auth/test-session` | Synthetic cookie roles | Enable only with `ENABLE_TEST_SESSION=true` non-production | Disabled in production (VERIFIED gate) |

### 9.4 How to obtain or reset credentials (safe)

1. Prefer **owner-managed** Supabase Auth users in the **authorized non-production** project.
2. Retrieve passwords from **Vercel Environment Variables** or the team’s approved credential vault — never from git.
3. Use in-app **Forgot password?** → email recovery → `/auth/callback` → `/reset-password`.
4. Never commit `.env.local`. Never read production secrets into chat logs.
5. `frontend/.env.example` shows placeholder anon key only.

### 9.5 Known login problems (DOCUMENTED + VERIFIED)

| Issue | Severity | Notes |
| --- | --- | --- |
| JWT missing `app_metadata.role` | Medium | Forces SQL role resolve (`resolve-role.ts`) |
| Faculty email selector mismatch | Low/Med | VERIFIED inconsistency |
| Unsigned test session cookie historically | Critical on preview | Mitigated by production hard-disable; preview still risky if enabled |
| Middleware default Supabase URL fallback hardcodes legacy staging ref | High operational risk | VERIFIED string `kpwdvvcschankgggitnj` in `middleware.ts` fallback — conflicts with current AGENTS.md ban of that ref |
| `.env.example` still points to legacy staging URL | High confusion risk | VERIFIED |
| Independent credential enforcement | — | Scripts exist; last pass REPORTED historically |

---

# Part E — Manual user manual

## 10. Step-by-step application execution

### 10.1 Required software

| Software | Version guidance | Evidence |
| --- | --- | --- |
| JDK | 1.8+ | `pom.xml` compiler 1.8 |
| Apache Maven | 3.6+ | README |
| Node.js | ≥ 20 | `frontend/package.json` engines |
| npm | Bundled with Node | — |
| Git | Any modern | — |
| Optional: Playwright browsers | For `scripts/verify_*` | package.json / scripts |

### 10.2 Repository setup

```bash
# Where: any working directory
git clone https://github.com/campxsync/CampXSync_V2.0.git
cd CampXSync_V2.0
git fetch origin
git checkout feature/landing-page-redesign   # or owner-approved working branch
```

**Prerequisites:** GitHub access.  
**Expected:** Clean tree matching remote.  
**Common errors:** Wrong branch (main is older baseline per historical digests).  
**Recover:** `git status`; checkout correct branch; do not reset without authorization.

### 10.3 Environment configuration (frontend)

```bash
# Where: frontend/
cp .env.example .env.local
# Edit .env.local with AUTHORIZED non-production values only.
# NEVER set production ref ekspahbsbwdpraaqfqui.
```

Required names (see §14). Also set server-only DB vars if residual SQL routes will run, and `API_GATEWAY_URL=http://localhost:8080` for gateway proxies.

### 10.4 Database connectivity

- Use only owner-approved non-production Supabase.
- Per `AGENTS.md` (current rules): development ref **`azulbaxszsqxymqmlwfe`** when authorized; **do not** use production `ekspahbsbwdpraaqfqui` or previous staging `kpwdvvcschankgggitnj`.
- **CONFLICTING:** Older trial docs and `.env.example` still describe `kpwdvvcschankgggitnj`. Follow **current AGENTS.md** unless owner re-authorizes.

Safe inspection only (example — do not run migrations):

```bash
# Conceptual — use Supabase SQL editor or psql with read-only credentials provided by owner
# SELECT current_database(), current_user;
```

### 10.5 Backend service startup

Build (repo root):

```bash
mvn clean package -DskipTests
```

Start services (each in its own terminal; repo root or module dir). Exact main classes VERIFIED:

```bash
# Gateway
mvn -pl api-gateway -am exec:java -Dexec.mainClass=com.campx.gateway.ApiGatewayApplication
# Or run packaged jar if built — confirm jar name after package

# Institute Admin :8081
mvn -pl services/institute-admin-service -am exec:java -Dexec.mainClass=com.campx.admin.institute.InstituteAdminApplication

# College Admin :8082
mvn -pl services/college-admin-service -am exec:java -Dexec.mainClass=com.campx.admin.college.CollegeAdminApplication

# Courses :8083
mvn -pl services/course-management-service -am exec:java -Dexec.mainClass=com.campx.academic.course.CourseManagementApplication

# ... similarly BatchManagementApplication :8086, TimetableManagementApplication :8087,
# AttendanceManagementApplication :8088, AnalyticsApplication :8092, etc.
```

**Note:** `exec:java` plugin may need confirmation in each module POM — if unavailable, run via IDE or `java -cp ...` after `mvn package`. **Exact jar launch lines beyond Application main class names: confirm after local package (NOT fully scripted in README).**

**Student service:** **cannot be started** — no Application `main()` found. Treat STU gateway routes as **BLOCKED** until entrypoint exists.

Set DB env vars before starting persistence-backed services (`CAMPX_DB_URL` / `SUPABASE_JDBC_URL`, user, password). Prefer `campx_app_server` style credentials when available.

### 10.6 API Gateway startup

Default port **8080**. Health: DOCUMENTED `/actuator/health` — **confirm in running process**.

### 10.7 Frontend startup

```bash
cd frontend
npm install
npm run dev
# Expected: http://localhost:3000
```

Production-like:

```bash
npm run build && npm run start
```

### 10.8 Authentication setup

1. Configure Supabase URL + anon key for authorized project.
2. Ensure Auth Site URL / redirect allowlist includes `http://localhost:3000/**`.
3. Create or retrieve test users in Supabase Auth linked to `iam` profiles/roles.
4. Optional: `ENABLE_TEST_SESSION=true` only on local/preview.

### 10.9 Login

1. Open `http://localhost:3000/login`.
2. Enter authorized email/password (or use staging email selector then paste password from vault).
3. Expect redirect to role home (`/platform`, `/college`, `/faculty`, `/student`) or `returnTo`.

### 10.10 Navigation

Use sidebar from `nav-config.ts` (§7). Preferences gear opens modal (DOCUMENTED in trial guide).

### 10.11 Using each implemented module

Follow role manuals in §11 and workflows in §12. For deferred modules, UI will not exist — do not invent.

### 10.12 Testing major workflows

See §12 and §16. Prefer documented scripts with env configured:

```bash
# Examples from repo (require secrets/env — do not embed secrets)
node scripts/verify_login_hardening.mjs
node scripts/verify_phase6_attendance.mjs
```

Last results: **REPORTED in historical docs only; not re-run here.**

### 10.13 Stopping safely

1. Stop Next.js with Ctrl+C.
2. Stop each Java process with Ctrl+C.
3. Do not kill shared cloud DBs.
4. Do not leave `ENABLE_TEST_SESSION=true` on shared preview without need.

---

## 11. Role-wise user manuals

### 11.1 Platform Administrator

| Step | What happens |
| --- | --- |
| After login | `/platform` dashboard (when role resolves) |
| Menus | Dashboard, Institutes, Onboard, Platform Audit |
| Actions | View aggregates; browse institutes; run onboarding wizard; view audit |
| After submit onboard | Dry-run unless owner approval header/path used (DOCUMENTED) |
| Verify | New tenant appears only if live provision authorized; else simulation output |
| Restrictions | Must not see raw student/faculty operational rows (DOCUMENTED isolation) |
| Pending | Role template UI; live provision UX confirmation |

### 11.2 College Administrator

| Step | What happens |
| --- | --- |
| After login | `/college` |
| Menus | Depts, Faculty, Students, Timetable, Batches, Attendance, Audit |
| Actions | Maintain masters; schedule; manage attendance corrections; review shortage; audit |
| Verify | KPI cards update; corrections increment version; audit entries appear |
| Restrictions | Faculty-only routes may still be accessible per middleware for college admin on `/faculty/**` |
| Pending | Faculty/timetable residual direct SQL paths; student service HTTP gap may break roster API |

### 11.3 Faculty

| Step | What happens |
| --- | --- |
| After login | `/faculty` |
| Menus | Today, Take Attendance, My Sessions, My Timetable |
| Actions | Open slot → mark P/A/L → submit → session locks |
| Verify | Reload remains read-only; sessions list shows submitted |
| Restrictions | Cannot decide attendance corrections (admin/HOD path) |
| Pending | Depends on gateway + attendance service running for full local stack |

### 11.4 Student

| Step | What happens |
| --- | --- |
| After login | `/student` |
| Menus | My Attendance only |
| Actions | View summary (demo/partial) |
| Pending | Interactive self-service **not implemented** — do not present as complete |

---

## 12. End-to-end workflow documentation

### WF-01 Faculty attendance capture (ACD-06)

| Field | Content |
| --- | --- |
| Starting role | Faculty |
| Starting screen | `/faculty` → `/faculty/attendance` |
| Preconditions | Auth; timetable slot; student roster; attendance service + gateway **or** historically direct DB on Vercel trial |
| Steps | Open slot → mark roster → Confirm & Submit to Ledger |
| Backend | Gateway `/api/v1/academics/attendance/sessions|records|submit` (cutover path) |
| DB effects | `acd.attendance_sessions`, `acd.attendance_records`; lock submitted |
| Expected | Locked session; toast success |
| Other roles | College admin may later correct |
| Failures | Duplicate session; 409 on edit after lock |
| Status | REPORTED verified in trial/waves; **full local gateway path NOT re-verified this session** |

### WF-02 Audited correction + shortage (ACD-06/10)

| Field | Content |
| --- | --- |
| Starting role | College Admin |
| Screen | `/college/attendance` |
| Preconditions | Submitted sessions; admin role |
| Steps | Filter shortage → open correction → justification ≥5 chars → save |
| Backend | Corrections via gateway; report may still be direct SQL |
| DB | record update + `row_version`; audit tables |
| Status | REPORTED; residual report SQL VERIFIED |

### WF-03 Platform onboarding (ADM-01)

| Field | Content |
| --- | --- |
| Starting role | Platform Admin |
| Screen | `/platform/institutes/new` |
| Preconditions | Platform auth |
| Steps | 5-step wizard |
| Backend | `/api/platform/onboard-tenant` → Gateway onboard |
| Notes | Dry-run default in trial (DOCUMENTED) |
| Status | REPORTED live on development ref in Wave 9 |

### WF-04 Student roster / batch assign

| Field | Content |
| --- | --- |
| Starting role | College Admin |
| Screens | `/college/students`, `/college/batches` |
| Backend | Students gateway; assign-batch gateway to ACD-04 |
| Blocker | **Student service HTTP entrypoint missing (VERIFIED)** for local STU routes |
| Status | Code cutover REPORTED; local E2E **BLOCKED** without STU server |

### WF-05 Preferences

| Field | Content |
| --- | --- |
| Role | Any authenticated |
| UI | Preferences modal |
| Backend | `/api/user/preferences` → Gateway |
| Status | REPORTED |

---

# Part F — Database, environment and infrastructure

## 13. Database inventory

### 13.1 Supabase project / environment references

| Ref ID | Role in docs | Current safety rule (`AGENTS.md`) |
| --- | --- | --- |
| `azulbaxszsqxymqmlwfe` | Agreed **development** ref | May use only when necessary and authorized |
| `kpwdvvcschankgggitnj` | Historical **staging** / trial | **Never connect or modify** (current rules) |
| `ekspahbsbwdpraaqfqui` | **Production** | **Never connect or modify** |

Production ref spelling in AGENTS.md / `frontend/src/lib/db.ts` is `ekspahbsbwdpraaqfqui` (VERIFIED).

### 13.2 Schemas (DOCUMENTED Oct 2026 staging introspection — not re-counted live)

`acd`, `audit`, `bud`, `cam`, `cfg`, `core`, `doc`, `exm`, `fin`, `hrm`, `iam`, `lms`, `obe`, `pay`, `plat`, `rpt`, `stu`, `sys`, `tax`, `wf` — **20 schemas**, **458 tables** (DOCUMENTED).

Major operational tables (non-exhaustive, DOCUMENTED):  
`core.tenants`, `core.colleges`, `core.departments`, `core.persons`, `iam.user_profiles`, `iam.roles`, `iam.role_assignments`, `iam.role_permissions`, `iam.permissions`, `acd.courses`, `acd.subjects`, `acd.batches`, `acd.batch_students`, `acd.timetable_entries`, `acd.attendance_sessions`, `acd.attendance_records`, `acd.attendance_corrections`, `stu.students`, `hrm.employees`, `audit.events`, `audit.change_log`, `sys.outbox_events`, `plat.platform_admins`, `cfg.*`.

### 13.3 Partitioned tables (DOCUMENTED)

Parents: `audit.access_events`, `audit.change_log`, `audit.events`, `cam.delivery_events`, `hrm.attendance_punches`, `lms.progress_events`.  
Monthly children historically through `_p202701`; `pg_cron` install/automation **DOCUMENTED as not configured**.

### 13.4 Views / functions / triggers / RLS / grants

- Extensive `iam.sc_*`, `core.current_tenant_id()`, `iam.custom_access_token_hook()`, `sys.ensure_partitions()`, `iam.guard_transition()` — DOCUMENTED.
- RLS policies exist in bootstrap + migrations — **live policy set NOT VERIFIED this session**.
- G1 least-privilege grants for `campx_app_server` — REPORTED on development ref.

### 13.5 Migration files present in repo (VERIFIED listing)

| File | Purpose (from name/docs) |
| --- | --- |
| `database/migrations/V20261011_01__fix_acd01_courses_rls_policies.sql` | ACD-01 courses RLS |
| `..._rollback__revert_acd01_courses_rls_policies.sql` | Rollback |
| `V20261014_01__enable_rls_on_monthly_partition_children.sql` | Partition child RLS |
| `V20261014_02__provision_test_tenant_staging.sql` | Test tenant |
| `V20261014_03__provision_staging_college_admin_identity.sql` | College admin identity |
| `V20261020_01__complete_partition_security_hardening.sql` | Further partition hardening |
| `V20261024_01__asymmetric_course_program_map_rls.sql` | Option C asymmetric RLS |
| Matching `*_rollback__*` files | Safe revert scripts |
| `Apply_ADM_Validators_And_Indexes.js` | Support script |

**Applied to which environment?** Historical docs claim staging/dev applications. **This inspection did not query any database** → mark **NOT VERIFIED** for current applied set.

### 13.6 Seed data files (VERIFIED present)

- `database/seed-data/staging_seed_college_a_and_b.sql` (+ rollback)
- `database/seed-data/wave0_dev_test_seed.sql` (+ rollback)

**Do not execute** without explicit owner approval and non-prod target verification.

### 13.7 Bootstrap DDL pack

Referenced as `Documentation/DatabaseDesign/Supabase/Scripts_V3.0/` (`00_`…`85_` scripts) in audit docs — **directory absent from this checkout (VERIFIED)**. Treat full DDL provenance as **EXTERNAL / NOT IN REPO** unless restored from another archive.

### 13.8 Production safeguards

1. `frontend/src/lib/db.ts` refuses JDBC/user containing production ref.
2. AGENTS.md bans prod + legacy staging refs.
3. No migrations/seeds without explicit approval.
4. Wave DB writes historically gated by owner phrases (`GO PARTITION-RLS-FIX`, etc.).

### 13.9 Safe database inspection instructions

1. Confirm target ref ID matches authorized non-prod.
2. Use read-only SQL editor or least-privilege user.
3. Prefer catalog queries (`pg_tables`, `pg_policies`) over data dumps.
4. Never run `80_seed.sql` / seed scripts casually (handover warnings).
5. Never apply production migrations from a cloud agent without owner-run change control.

---

## 14. Environment configuration

### 14.1 Environment files (VERIFIED)

| File | Notes |
| --- | --- |
| `frontend/.env.example` | Only committed example found under search |
| `frontend/.env.local` | Local secrets — **must not commit; agents must not read** per AGENTS.md |
| Root `.env.local` | Same ban |
| Vercel project env | Configured in Vercel UI (`docs/trial/VERCEL_ENV.md`) |

### 14.2 Variable catalogue (names only)

| Variable | Purpose | Required | Example format | Secure source |
| --- | --- | --- | --- | --- |
| `NEXT_PUBLIC_SUPABASE_URL` | Supabase API URL | Yes (FE) | `https://<ref>.supabase.co` | Vercel / `.env.local` |
| `NEXT_PUBLIC_SUPABASE_ANON_KEY` | Publishable anon key | Yes (FE) | JWT-like string | Vercel / `.env.local` |
| `NEXT_PUBLIC_APP_URL` | App base URL | Optional | `http://localhost:3000` | Env |
| `API_GATEWAY_URL` / `NEXT_PUBLIC_GATEWAY_URL` / `NEXT_PUBLIC_API_GATEWAY_URL` | Gateway base | Required for cutover routes | `http://localhost:8080` | Env |
| `SUPABASE_JDBC_URL` / `CAMPX_JDBC_URL` / `CAMPX_DB_URL` / `DATABASE_URL` | JDBC/Postgres URL | Yes for residual SQL + Java persistence | `jdbc:postgresql://...` or URL | Secret store |
| `SUPABASE_USER` / `CAMPX_DB_USER` / `CAMPX_DB_USERNAME` | DB user | Yes when using JDBC | username | Secret store |
| `SUPABASE_PASSWORD` / `CAMPX_DB_PASSWORD` | DB password | Yes when using JDBC | secret | Secret store |
| `CAMPX_TEST_ENV` | Test env label | Staging/dev scripts | `staging` / `development` | Env |
| `ENABLE_TEST_SESSION` | Allow test cookie | Dev/preview only | `true`/`false` | Env |
| `CAMPX_STAGING_TEST_PASSWORD` | Scripted login tests | Scripts only | secret | Vercel/secret store |
| `VERCEL_ENV` / `NODE_ENV` / `NEXT_PUBLIC_ENVIRONMENT` / `DEPLOYMENT_ENV` | Runtime mode; test-session gate | Set by platform | `production` etc. | Platform |
| `PORT` | Override Java listen port | Optional | `8088` | Env |
| Gateway HMAC secrets | Downstream trust | When HMAC enforced | secret | Secret store — **exact var names: confirm in GatewayHmacVerifier / service config (NOT fully enumerated here)** |

Never place service-role keys in `NEXT_PUBLIC_*`.

---

## 15. Ports and services

| Service | Technology | Port | Startup command (verified main class) | Health check | Dependencies |
| --- | --- | --- | --- | --- | --- |
| Next.js ERP | Node/Next | 3000 (default) | `cd frontend && npm run dev` | Open `/login` | Supabase; optional Gateway/DB |
| API Gateway | Java | 8080 | `ApiGatewayApplication` | DOCUMENTED `/actuator/health` | Downstream services |
| Institute Admin | Java | 8081 | `InstituteAdminApplication` | Service-specific | DB optional/mode |
| College Admin | Java | 8082 | `CollegeAdminApplication` | — | DB |
| Course Mgmt | Java | 8083 | `CourseManagementApplication` | — | DB |
| Curriculum | Java | 8084 | `CurriculumManagementApplication` | metrics routes | Often in-memory |
| Subject Mgmt | Java | 8085 | `SubjectManagementApplication` | metrics | — |
| Batch Mgmt | Java | 8086 | `BatchManagementApplication` | metrics | DB |
| Timetable | Java | 8087 | `TimetableManagementApplication` | metrics | DB |
| Attendance | Java | 8088 | `AttendanceManagementApplication` | metrics | DB |
| Academic Calendar | Java | 8089 | `AcademicCalendarApplication` | metrics | — |
| Learning Resources | Java | 8090 | `LearningResourceApplication` | metrics | — |
| Assessment Mapping | Java | 8091 | `AssessmentMappingApplication` | metrics | — |
| Analytics | Java | 8092 | `AnalyticsApplication` | metrics | DB |
| Student | Java | 8093 (gateway intent) | **MISSING Application main** | N/A | **BLOCKED** |
| Public landing / home | Next | 3000 (conflict if simultaneous) | `npm run dev` in app dir | `/` | None/DB N/A |
| campx-logger HTTP API | Java logger | **9898** | Via logger server config (`campx.logger.server.port`) | DOCUMENTED in logger properties | Optional; not required for UI demo |
| MongoDB (legacy infra) | Docker Compose | **27017** | `infrastructure/mongodb/docker-compose.yml` | Mongo health | **Legacy only** — Postgres is SoT; do not assume product runtime |
| Docker/K8s/Helm (Java) | Infra dirs | — | **Empty** (`.gitkeep` only for docker/k8s/helm) | — | NOT IMPLEMENTED in checkout |

**Gateway-owned endpoints (VERIFIED in backend inventory):** `GET /actuator/health`, `GET /api/v1/gateway/routes`, `GET /api/v1/auth/me` (JWT + identity resolution).

Gateway route prefixes: see `api-gateway/.../GatewayConfig.java` and `docs/api/API_GATEWAY_ROUTES.md` (large catalogue; treat source `GatewayConfig` as authoritative if docs drift).

**Local multi-service helper (test sources):** `api-gateway/src/test/java/com/campx/gateway/StagingClusterApplication.java` starts a subset (historically 8081–8083 + gateway 8080) — **not** a full production launcher.

---

# Part G — Testing and quality

## 16. Test inventory

**Important:** This handover did **not** re-execute test suites. Pass counts below are **REPORTED** from project documents dated ≈2026-10.

| Suite | Location | Execution command | Purpose | Last verifiable result | Pass/fail | Limitations |
| --- | --- | --- | --- | --- | --- | --- |
| Maven unit/in-memory (multi-module) | `*/src/test/java` | `mvn test` or per `-pl` | Domain + gateway | Wave 10 consolidated: 957 passed / 51 skipped REPORTED | REPORTED pass | Live tests skipped offline |
| API Gateway | `api-gateway/src/test` | `mvn test -pl api-gateway "-Dtest=!Live*,!DevDatabaseSeedRunner"` | Routing/JWT/HMAC | 154/154 REPORTED | REPORTED | — |
| Institute Admin | `services/institute-admin-service` | in-memory flags in PROGRESS | ADM-01 | 402/402 REPORTED | REPORTED | Live skipped |
| College Admin | `services/college-admin-service` | `mvn test -pl ...` | ADM-02 | 114–145 REPORTED variants | REPORTED | Live skipped |
| Course / Batch / Timetable / Attendance / Analytics / Student | respective modules | `mvn test -pl ... "-Dtest=!Live*"` | Domain | Counts in PROGRESS | REPORTED | — |
| Live Postgres `Live*` tests | same | Requires authorized DB + env | RLS/persistence | Passes REPORTED on `azulbaxszsqxymqmlwfe` in waves | REPORTED | Do not run without approval |
| Frontend tsc | `frontend/` | `npx tsc --noEmit` | Types | 0 errors REPORTED Wave 10 | REPORTED | Not re-run |
| Frontend build | `frontend/` | `npm run build` | Prod compile | 0 errors REPORTED | REPORTED | Not re-run |
| Login hardening scripts | `scripts/verify_login_hardening.mjs` etc. | `node scripts/...` | Auth | Historical pass counts DOCUMENTED | REPORTED | Needs secrets |
| Phase browser scripts | `scripts/verify_phase*.mjs` | `node ...` | E2E browser | Historical PASS DOCUMENTED | REPORTED | Needs deployed/local + secrets |
| Playwright axe | frontend devDependency | via scripts | A11y | DOCUMENTED WCAG AA | REPORTED | — |

### 16.1 Manual demonstrations

- Trial walkthrough: `docs/trial/DEMO_SCRIPT.md`, `TRIAL_GUIDE.md`
- Screenshots: §8

---

## 17. Known bugs and technical debt

| ID | Item | Severity | Impact |
| --- | --- | --- | --- |
| BUG-FE-FAC-EMAIL | Faculty staging selector email vs highlight mismatch | Medium | Confusing demo login UX |
| BUG-MW-FALLBACK-REF | Middleware fallback Supabase URL uses banned legacy staging ref | High | Misconfiguration if env missing |
| DEBT-ENV-EXAMPLE | `.env.example` still shows legacy staging URL | High | Onboarding hazard |
| RISK-RLS-BYPASS | Direct SQL via privileged DB role bypasses RLS | Critical (if privileged user used) | Cross-tenant exposure |
| RISK-TEST-SESSION | Unsigned/test session on non-prod when enabled | Critical on public preview | Auth bypass |
| RISK-GIT-BYPASS-SECRET | Historical Vercel bypass secret in git history (audit RSK-03) | Critical until rotated | Preview protection bypass |
| GAP-STU-HTTP | No student-service Application main | High | Gateway STU routes cannot be served locally |
| DEBT-RESIDUAL-SQL | 7 `@/lib/db` consumers remain | High | Architecture drift; RLS reliance |
| DEBT-INMEM | Several ACD services still in-memory historically | Medium | Data loss on restart |
| DEBT-BOOTSTRAP-MISSING | Bootstrap SQL pack not in repo | High | Cannot rebuild DB from git alone |
| DEBT-EMPTY-INFRA | docker/k8s/helm empty | Medium | No standard deploy scripts |
| DEBT-MOBILE | mobile-app empty | Medium | Client independence incomplete |
| DEBT-CAM01 | Communications module absent | Medium | Spec gap |
| DEBT-PARTITIONS | Partitions expire Jan 2027 without pg_cron | Medium | Future insert failures |
| DEBT-DOC-DRIFT | Trial docs vs AGENTS.md env refs; wave port number drift | High | Operator confusion |
| DEBT-OPENAPI | Limited OpenAPI (few services) | Medium | Contract gaps |
| DEBT-IL | Intelligence Layer live delivery pending | Medium | Events unused downstream |

---

# Part H — Pending work and project roadmap

## 18. Complete pending work register

| ID | Module | Feature/Task | Required outcome | Current state | Blocker | Dependencies | Priority |
| --- | --- | --- | --- | --- | --- | --- | --- |
| P-001 | STU-01 | HTTP server / Application main for student-service | Runnable service on 8093 | NOT STARTED (entrypoint) | Missing main | Controller exists | CRITICAL |
| P-002 | Frontend | Retire residual `@/lib/db` consumers (7) | All product data via Gateway | PARTIALLY IMPLEMENTED | Faculty service stub; export API | Java APIs | CRITICAL |
| P-003 | HRM-01 | Faculty Java service + gateway API | Replace FE faculty SQL | NOT STARTED (service stub empty) | Empty `faculty-service` | HRM schema | HIGH |
| P-004 | ACD-05 FE | College timetable page cutover | No direct SQL on page | PARTIALLY IMPLEMENTED | — | Timetable API | HIGH |
| P-005 | ACD-10 | Attendance report/export via Gateway | Remove report direct SQL | PARTIALLY IMPLEMENTED | Export queue | Analytics | HIGH |
| P-006 | AUD | Platform audit page via Gateway | Remove direct SQL | PARTIALLY IMPLEMENTED | — | ADM-01 audit API | HIGH |
| P-007 | STU-02 | Interactive student portal | Real data workflows | PARTIALLY IMPLEMENTED | STU APIs | STU-01 | HIGH |
| P-008 | IAM | Align env examples + middleware fallbacks with AGENTS refs | Safe defaults | IN PROGRESS / debt | Owner env decision | Secrets | CRITICAL |
| P-009 | IAM | Custom access token hook guarantees role claims | JWT carries role | IMPLEMENTED — NOT VERIFIED | Dashboard config | Supabase | HIGH |
| P-010 | Security | Confirm Vercel bypass secret rotation | Secret not reusable from git history | NOT VERIFIED | Owner Vercel access | — | CRITICAL |
| P-011 | Security | Confirm no privileged owner role used by FE pool | Least privilege | NOT VERIFIED live | Owner | G1 | CRITICAL |
| P-012 | ADM-01 | Role template UI (ADM01-05) | E2E UI | NOT STARTED | — | Endpoints exist | MEDIUM |
| P-013 | ACD-02/07/08/09 | Postgres persistence + FE | Full academic suite | PARTIALLY IMPLEMENTED / NOT STARTED UI | Prioritization | ACD-01 | MEDIUM |
| P-014 | LMS-01..10 | Full LMS product | Module delivery | NOT STARTED | Roadmap | ACD | LOW/PHASE |
| P-015 | EXM-01..09 | Full examination product | Module delivery | NOT STARTED | Empty stub service | STU/ACD | LOW/PHASE |
| P-016 | FIN-01..10 | Full finance product | Module delivery | NOT STARTED | — | STU | LOW/PHASE |
| P-017 | HRM-02..09 | Advanced HRMS | Module delivery | NOT STARTED | — | HRM-01 | LOW/PHASE |
| P-018 | CAM-01 | Communications | Spec + build | ABSENT | Spec missing | — | MEDIUM |
| P-019 | Shared/IL | Outbox relay + Intelligence Layer | Live consumption | PENDING | Endpoint | Outbox | HIGH |
| P-020 | Mobile | Android/iOS clients | Client independence | NOT STARTED | Gateway stability | APIs | MEDIUM |
| P-021 | Infra | Docker/K8s/compose | Repeatable local/prod runtime | NOT STARTED | Empty dirs | Ports | HIGH |
| P-022 | DB | Restore bootstrap DDL into repo or document external archive | Rebuildability | BLOCKED/UNKNOWN | Missing files | — | HIGH |
| P-023 | DB | pg_cron partition maintenance | No Jan 2027 cliff | NOT STARTED | Owner approve | Supabase | MEDIUM |
| P-024 | Wave 11 | Production readiness cutover | Prod go-live | BLOCKED | Explicit auth required; security gaps | Waves 0–10 | OWNER DECISION |
| P-025 | Docs | Reconcile trial guide env refs with AGENTS.md | Single source of truth | OWNER DECISION REQUIRED | — | — | HIGH |
| P-026 | Testing | Re-run full suites on clean machine | Fresh evidence | NOT VERIFIED this session | Time/secrets | Env | HIGH |
| P-027 | Onboarding | Remove dry-run ambiguity for demos | Clear live vs sim UX | PARTIAL | Owner phrase | ADM-01 | MEDIUM |
| P-028 | OpenAPI | Gateway + all services contracts | Published specs | PARTIAL | Effort | Gateway | MEDIUM |
| P-029 | G3 | JDK/framework decision | Stay on Java 8 or upgrade | OWNER DECISION REQUIRED | — | All services | MEDIUM |
| P-030 | Hosting | Decide Java/Gateway hosting region near DB | Latency/SLA | OWNER DECISION REQUIRED | — | Supabase region | HIGH |

Classification legend used in Status column matches the task vocabulary (NOT STARTED, IN PROGRESS, PARTIALLY IMPLEMENTED, IMPLEMENTED — NOT VERIFIED, VERIFIED COMPLETE, BLOCKED, OWNER DECISION REQUIRED, DEFERRED).

---

## 19. MVP and first college demonstration readiness

### 19.1 Must complete before first demonstration

| Item | Why |
| --- | --- |
| Authorized non-prod Supabase + working Auth users for Platform/College/Faculty | Cannot demo login otherwise |
| Confirm which runtime path demo uses: **Vercel direct-SQL legacy** vs **local Gateway+Java** | Mixed architecture; demos fail if wrong assumption |
| If Gateway path: start Gateway + required Java services; **fix STU HTTP entrypoint or avoid student API demos** | Broken roster otherwise |
| Fix/configure env so middleware does not fall back to banned ref | Safety + login |
| Verify attendance capture → lock → admin correction → shortage filter on the chosen environment | Core demo narrative |
| Disable or tightly protect test-session on any public URL | Security |
| Use `docs/trial/DEMO_SCRIPT.md` scope; do not promise EXM/FIN/LMS | Expectation control |

### 19.2 Can complete after first demonstration

- Role template UI
- Full student self-service
- Remaining direct SQL cutovers (if demo uses paths that already work)
- LMS/EXM/FIN/HRMS advanced modules
- Mobile clients
- Intelligence Layer live wiring
- Partition cron automation
- OpenAPI completeness

### 19.3 Must complete before production deployment

- Wave 11 + owner authorization
- Production migrations under change control
- FORCE RLS / least-privilege app role on production
- Test-session impossible in production (code present; verify config)
- Rotate any leaked bypass/secrets; purge if required
- No privileged FE DB role
- CI/CD with non-prod promotion gates
- Backup/restore runbooks
- Legal/security review of tenant isolation evidence on **production-like** config
- Remove or gate staging account selectors on production builds (OWNER DECISION)

**Do not downgrade security/data-integrity items out of §19.3.**

---

## 20. Recommended execution sequence

### Phase 0 — Knowledge & environment alignment
- **Objective:** One authorized non-prod target; docs/env aligned  
- **Modules:** IAM, docs  
- **Prerequisites:** Owner confirms which Supabase ref is active for demos/dev  
- **Deliverables:** Updated env examples (separate change task); credential vault access  
- **Completion criteria:** Local login works against authorized ref  
- **Verify:** Login + role routing for 3 roles  

### Phase 1 — Close architecture holes for demo path
- **Objective:** STU HTTP server; residual SQL cutover for demo-critical screens  
- **Modules:** STU-01, HRM-01, ACD-05 FE, ACD-10 export, AUD platform  
- **Prerequisites:** Phase 0  
- **Deliverables:** Runnable STU; gateway-only faculty/timetable/report/audit where demo needs  
- **Completion criteria:** WF-01..03 on local or approved cloud without privileged SQL surprises  
- **Verify:** Browser + gateway logs + DB read-back  

### Phase 2 — Hardening & evidence refresh
- **Objective:** Re-run Maven + script suites; security checklist  
- **Modules:** All active  
- **Prerequisites:** Phase 1  
- **Deliverables:** Fresh test evidence pack  
- **Completion criteria:** Recorded pass/fail with dates  
- **Verify:** Attach logs under `docs/reports/`  

### Phase 3 — Deferred ERP modules (post-demo)
- **Objective:** LMS → EXM/FIN → HRMS advanced per product roadmap  
- **Prerequisites:** Stable Gateway contracts  
- **Preserve:** Existing architecture decisions  

### Phase 4 — Production readiness (Wave 11)
- **Objective:** Only after explicit owner GO  
- **Prerequisites:** §19.3  
- **Completion criteria:** Owner-signed go-live  

---

# Part I — Operational safety

## 21. Precautions and things to avoid

### 21.1 Checklist

- [ ] Identify environment: local / authorized dev / banned staging / production  
- [ ] Confirm Supabase ref ID before any DB action  
- [ ] Never use production ref `ekspahbsbwdpraaqfqui`  
- [ ] Never use banned staging ref `kpwdvvcschankgggitnj` unless owner explicitly re-authorizes and updates AGENTS.md  
- [ ] No migrations/seeds without named approval  
- [ ] Backup before any approved write  
- [ ] Secrets only in Vercel/vault/`.env.local` (gitignored)  
- [ ] Do not print secrets in docs, tickets, or chat  
- [ ] Do not enable `ENABLE_TEST_SESSION` on public production  
- [ ] Prefer `campx_app_server` / non-bypass roles for app SQL  
- [ ] Do not `git reset --hard`, force-push, or clean untracked without authorization  
- [ ] Avoid casual dependency upgrades (Java 8 constraint)  
- [ ] Check ports 3000/8080–8093 free  
- [ ] Gateway must strip client identity headers (do not “simplify” security)  
- [ ] Do not bypass Gateway for new features  
- [ ] Test before commit  
- [ ] Deploy only via approved pipeline  

### 21.2 Never run casually

- Production SQL, `DROP`, `TRUNCATE`, grant changes  
- Seed scripts against shared DB  
- `GO PARTITION-*` / provision phrases without understanding  
- `git filter-repo` / history rewrite without security process  
- Committing `.env.local`  

### 21.3 Pre-execution checklist

1. Branch name known; tree clean or changes understood  
2. Env vars present; ref allowlisted  
3. Needed services listed  
4. Rollback plan for writes  

### 21.4 Pre-deployment checklist

1. §19.3 satisfied  
2. Build green  
3. Secrets rotated if exposed historically  
4. RLS/role verified on target  
5. Test session disabled  
6. Owner sign-off  

---

## 22. Troubleshooting guide

| Problem | Likely cause | Recovery |
| --- | --- | --- |
| App will not start (FE) | Node version; missing deps | Use Node ≥20; `npm install` |
| FE compile failures | TS errors | `npx tsc --noEmit`; fix reported files |
| Backend startup fail | Port in use; missing main; DB required in deployed mode | Free port; check Application class; set persistence env |
| Student API 502/connection refused | **No STU HTTP server** | BLOCKED until entrypoint added; or avoid route |
| DB connection fail | Bad JDBC URL/user; SSL; banned ref guard | Check env; `db.ts` throws on prod ref |
| Login fail | Wrong project users/password; anon key | Verify Auth users in correct project |
| JWT/role issues | Missing claims; resolve-role SQL fail | Check profiles/assignments; token hook |
| Authorization / access-denied | Wrong role prefix; inactive; suspended tenant | Check reason query param; IAM data |
| RLS errors | Missing JWT claims in DB session | Ensure `UserSecurityContext` sets claims |
| API errors | Gateway down; HMAC fail; service down | Start chain; check signatures/time skew |
| Missing screens | Deferred module | Expected for EXM/FIN/LMS |
| Port conflicts | Two Next apps on 3000 | Use `-p` different ports |
| Storage failures | Not implemented | Expected |
| Failed migrations | Manual/unauthorized | Stop; restore from backup; owner process |
| Failed tests | Env missing; live skipped | Distinguish skip vs fail; supply TestEnvironmentGuard vars |

Unresolved items remain marked UNKNOWN when environment-specific.

---

# Part J — Project knowledge preservation

## 23. Important project documents

| Filename | Path | Purpose | Module | Authority | Notes |
| --- | --- | --- | --- | --- | --- |
| AGENTS.md | `/AGENTS.md` | Agent preflight & safety | Cross | **Authoritative safety** | Read first |
| campxsync-wave-control.md | `.agent/rules/campxsync-wave-control.md` | Wave discipline | Cross | Authoritative process | — |
| PROGRESS.md | `docs/project-control/PROGRESS.md` | Wave 0–10 checkpoint | Cross | Authoritative for Java waves | Dated 2026-10-22 |
| WAVE plan | `docs/project-control/WAVE_IMPLEMENTATION_PLAN_W4-W11.md` | Wave plan | Cross | Supporting | `AGENTS.md` cites `docs/project-control/WAVE_IMPLEMENTATION_PLAN.md` which is **missing** at that path; copy also under `docs/CampXSync_Wave_Control_Revision/` |
| G1 proposed SQL | `docs/reports/wave-4/g1-proposed-sql/` | Least-privilege / RLS proposals | Security/DB | Supporting | Not all applied via `database/migrations/` |
| OpenAPI (partial) | `services/curriculum-service/openapi.yaml`, `services/subject-management-service/openapi.yaml` | Service contracts | ACD-02/03 | Supporting | Gateway has no OpenAPI in-repo |
| Defect log | `docs/trial/DEFECT_LOG.csv` | Trial defects | Cross | Historical | Mostly closed cosmetic examples |
| NEXT_ANTIGRAVITY_TASK.md | `prompts/NEXT_ANTIGRAVITY_TASK.md` | Next task; Wave 11 stop | Cross | Authoritative stop | Do not start W11 without GO |
| JavaBackendIntegration.md | `docs/architecture/JavaBackendIntegration.md` | Architecture DEC | Cross | Authoritative intent | Status Proposed historically |
| HANDOVER.md | `docs/handover/HANDOVER.md` | Phase handovers | Cross | Historical | Early phases |
| CAMPXSYNC_HANDOVER_DIGEST.md | `docs/audit/` | Executive digest | Cross | Historical snapshot Oct 19 | Pre-wave completion relative to W10 |
| CAMPXSYNC_COMPLETE_PROJECT_REPORT.md | `docs/audit/` | Full audit | Cross | Historical | — |
| Feature / API / DB / Security audits | `docs/audit/CAMPXSYNC_*` | Inventories | Cross | Supporting | May conflict with later waves |
| Trial pack | `docs/trial/*` | Demo ops | MVP | Supporting | Env refs may be outdated vs AGENTS |
| MVP baseline/backlog/progress | `docs/mvp/*` | Track B | ADM/ACD | Supporting | — |
| Wave completion reports | `docs/reports/wave-N/*` | Evidence | Per wave | Supporting/REPORTED | — |
| API_GATEWAY_ROUTES.md | `docs/api/` | Route catalogue | Gateway | Supporting; prefer source if drift | Huge |
| ACD specs | `docs/architecture/ACD-*.md` | Module specs | ACD | Authoritative intent | — |
| WALKTHROUGH.md | `docs/architecture/WALKTHROUGH.md` | Architecture walkthrough | Cross | Supporting | — |
| MASTER_EXECUTION_PROMPT.md | `docs/` | Master execution | Cross | Historical/process | — |
| STATUS / MVP consolidated | `docs/STATUS_REPORT.md`, `docs/CAMPXSYNC_MVP_CONSOLIDATED_STATUS_REPORT.md` | Status | Cross | Supporting | Check dates |
| Login hardening scope | `docs/Login_Hardning_Scope.md` | Auth hardening | IAM | Supporting | Filename spelling historical |
| This document | `docs/project-handover/CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md` | Whole-project handover | Cross | **Current inspection baseline** | 2026-12-07 |

**Conflicting / outdated documentation:** trial/audit env refs vs AGENTS.md; wave report ports vs `GatewayConfig`; Oct 19 “Java dormant” vs Waves 0–10 cutover; KNOWN_LIMITATIONS “zero blockers” vs remaining security production gaps.

---

## 24. Important git and repository information

### 24.1 Structure (VERIFIED)

```
CampXSync_V2.0/
  api-gateway/  database/  docs/  frontend/  home/  infrastructure/
  logger/  mobile-app/  platform/  prompts/  scripts/  services/  sites/
  AGENTS.md  pom.xml  README.md  vercel.json  ...
```

### 24.2 Branches (VERIFIED local/remote names)

| Branch | Notes |
| --- | --- |
| `feature/landing-page-redesign` | **Current checkout** HEAD `d7c9cc3f` |
| `main` | Default remote HEAD; historically behind Review/work branches |
| `ReviewBranch` | Historical MVP/audit baseline |
| `feature/java-backend-integration` | Wave work documented |
| `Dev1.0Branch` | Older |
| `cursor/*` | Landing/logo experiments |
| backups `backup/stm-02-*` | Backups |

### 24.3 Recent significant commits (on current branch history)

Landing redesign / publish home; earlier: ACD-01 RLS, wave-4 student, wave-0 security, Java integration docs, audit pack, login hardening — see `git log`.

### 24.4 Uncommitted changes at inspection

None observed (`git status` clean on `feature/landing-page-redesign`).

### 24.5 Files that must not be overwritten casually

- Safety rules: `AGENTS.md`, `.agent/rules/*`
- Auth/security: `middleware.ts`, `test-session-gate.ts`, `db.ts` prod guard, Gateway header strip/HMAC
- Wave evidence: `docs/reports/**`, `docs/project-control/PROGRESS.md`
- Migrations/seeds without approval

### 24.6 Build scripts

- `mvn clean test` / `mvn clean package -DskipTests` (README)
- `frontend`: `dev` / `build` / `start` / `lint`
- `scripts/*.mjs` verification utilities

---

## 25. HOW TO CONTINUE CAMPXSYNC WITHOUT LOSING EXISTING PROJECT KNOWLEDGE

### 25.1 Read first (mandatory)

1. This handover document  
2. `AGENTS.md`  
3. `.agent/rules/campxsync-wave-control.md`  
4. `docs/project-control/PROGRESS.md`  
5. `docs/architecture/JavaBackendIntegration.md`  
6. `prompts/NEXT_ANTIGRAVITY_TASK.md`  
7. Latest relevant `docs/reports/wave-*/COMPLETION_REPORT.md`  
8. For demos: `docs/trial/TRIAL_GUIDE.md` **with env-ref caveats**

### 25.2 Authoritative specifications

- Safety & refs: `AGENTS.md`  
- Architecture path: UI → Gateway → Java → Postgres  
- Module intents: `docs/architecture/*`, audit feature inventory  
- Runtime ports/routes: **source** `GatewayConfig.java` + `*Application.java`

### 25.3 Decisions that must be preserved

See §5.1. Do not reintroduce MongoDB as SoT, bypass Gateway for new domains, or silently use in-memory auth in production-like runs.

### 25.4 Module completeness snapshot

- **Most advanced:** IAM login, ADM platform/college UI, ACD attendance/timetable/batches/analytics vertical slice, audit viewing  
- **Pending/blocked:** STU HTTP server, residual SQL, deferred ERP domains, Wave 11  

### 25.5 Safe environments

Only owner-approved non-production (currently documented development ref `azulbaxszsqxymqmlwfe`).  

### 25.6 Next tasks

1. Owner env/doc reconciliation (P-008/P-025)  
2. STU Application entrypoint (P-001)  
3. Residual SQL cutovers for demo-critical paths (P-002…)  
4. Security verification items (P-010/P-011)  
5. Wave 11 only with explicit GO  

### 25.7 Reusable starter instruction for any future AI/developer

```text
You are working on CampXSync_V2.0. Before any implementation:
1) Read docs/project-handover/CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md,
   AGENTS.md, .agent/rules/campxsync-wave-control.md, docs/project-control/PROGRESS.md,
   and docs/architecture/JavaBackendIntegration.md.
2) Inspect the actual repository (routes, services, migrations, env examples). Do not invent
   screens, APIs, tables, ports, credentials, or implementation status.
3) Preserve architecture: UI → API Gateway → Java domain services → Supabase/PostgreSQL.
4) Never connect to production Supabase ref ekspahbsbwdpraaqfqui or banned staging
   kpwdvvcschankgggitnj. Use only owner-authorized non-production refs.
5) Never print secrets. Never run migrations/seeds without explicit approval.
6) Distinguish VERIFIED vs DOCUMENTED vs REPORTED vs UNKNOWN in all status claims.
7) Do not start Wave 11 / production cutover without explicit owner authorization.
8) Prefer fixing residual direct SQL and missing service entrypoints over new modules
   unless the owner prioritizes otherwise.
```

---

# Part K — Final verification

## 26. Self-audit before delivering

| Check | Result |
| --- | --- |
| All canonical modules included? | YES (63+ stubs/shared) |
| Discovered ERP screens included? | YES (frontend app router pages) |
| Exact frontend routes recorded? | YES |
| Source paths correct? | YES for listed files |
| Login entry points documented? | YES |
| Credentials handled securely? | YES (names/refs only) |
| Startup commands included? | YES with caveats on exec plugin/jars |
| Environment requirements documented? | YES |
| Database details verified live? | **NO — DOCUMENTED/NOT VERIFIED live** |
| Implementation statuses evidence-based? | YES with labels |
| Pending items comprehensive? | YES register §18 |
| Architectural decisions preserved? | YES |
| Production precautions clear? | YES |
| New developer can operate without AI? | YES for documented paths; blocked items called out |

### Could not verify

- Live reachability of Vercel alias/preview  
- Current applied migration set on any Supabase project  
- Current password validity for demo emails  
- Whether Vercel bypass secret was rotated  
- Whether production DB has migrations  
- Re-running of Maven/Playwright suites on this machine  
- Presence of external bootstrap SQL archive  
- Intelligence Layer production endpoint  
- Exact HMAC secret env var names in all services  

### Inspection gaps

- Deep line-by-line review of every Java controller method  
- Full OpenAPI parity check vs GatewayConfig  
- Binary `.docx` / AllModules archive paths cited in docs but absent from this clone  
- `home/` vs `sites/public-landing/` which host is live `campxsync.com` — **NOT VERIFIED** (both claim the domain in metadata)  
- Whether `StagingClusterApplication` is intended for operator use outside tests  

### Follow-up merge from parallel repository explorers (2026-12-07)

Material confirmations from [Explore frontend routes/screens](bc-df932952-b06d-5dc3-90c1-8fcd1db89ade), [Explore backend services/APIs](bc-72f85245-f49c-5ad8-a87a-ea81c1541784), and [Explore database and docs](bc-31241c74-c914-5325-8ed0-ed5be022ebfe) were merged into §§6.4, 15, 23 and this section. They **corroborate** (do not overturn) the earlier inventory: STU-01 lacks HTTP bootstrap; residual `@/lib/db` paths; empty `platform/*` and k8s/docker/helm stubs; bootstrap `Documentation/.../Scripts_V3.0/` missing; IADM/CADM names absent from code; public `home`/`public-landing` `/login` pages are placeholders.

Additional env **names** from gateway/logger/scripts (values never recorded): `CAMPX_INTERNAL_SECRET`, `CAMPX_INTERNAL_AUTH_ENABLED`, `CAMPX_SUPABASE_JWT_SECRET` / `SUPABASE_JWT_SECRET`, `CAMPX_SUPABASE_JWKS_URL`, `CAMPX_ALLOWED_ORIGINS`, `CAMPX_PERSISTENCE_MODE`, `CAMPX_BIND_HOST`, `CAMPX_LOG_*`, `CAMPX_STAGING_PLATFORM_ADMIN_TEST_PASSWORD`, `CAMPX_STAGING_FACULTY_TEST_PASSWORD`, `DEMO_USER_PASSWORD`, `SUPABASE_SERVICE_ROLE_KEY` (must never be public).

---

## 27. Deliverable statement

This file is the single comprehensive Markdown handover requested:

**`docs/project-handover/CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md`**

No application code or existing specifications were modified to produce this document beyond adding this handover file.

---

# Appendix — Counts and unresolved items

## A. Inventory counts (this inspection)

| Metric | Count |
| --- | --- |
| Canonical modules in audit catalogue | 63 |
| Additional stub/empty service dirs | 5 (`ai`, `examination`, `faculty`, `identity`, `notification`) |
| ERP page.tsx screens (app router) | **21** `page.tsx` files under `frontend/src/app` (VERIFIED count; includes landing, auth, access-denied, and role dashboards) |
| Verified ERP UI routes (path inventory) | **21** primary UI paths (`/`, `/login`, `/reset-password`, `/access-denied`, `/platform`, `/platform/institutes`, `/platform/institutes/new`, `/platform/audit`, `/college`, `/college/departments`, `/college/faculty`, `/college/students`, `/college/timetable`, `/college/batches`, `/college/attendance`, `/college/audit`, `/faculty`, `/faculty/attendance`, `/faculty/sessions`, `/faculty/timetable`, `/student`) plus `/auth/callback` route handler |
| Next.js API route.ts files | **16** (VERIFIED count, including `/auth/callback`) |
| Public app extra routes | `home/` 2 pages; `sites/public-landing/` 3 page-like routes |
| Java services with main() | 12 + Gateway |
| Java services without main() but code present | 1 (student-service) |
| Empty service stubs | 5 |
| Gateway default ports mapped | 8080–8093 (+ logger **9898**; legacy Mongo **27017**) |
| Residual `@/lib/db` imports | 7 files VERIFIED |
| Migration SQL files (forward+rollback approx) | 12 SQL + 1 JS in migrations dir; 4 seed SQL files |
| Pending register rows (§18) | 30 |

## B. Work item rollup (approximate from §18 + module table)

| Class | Approx count |
| --- | --- |
| Completed / mostly implemented (MVP slice + waves) | ~12–15 module areas |
| Pending / partial / not started register items | 30 listed + 51 deferred canonical modules |
| Blocked | STU HTTP; Wave 11; banned DB refs; missing bootstrap pack |
| Unverified live | Migrations applied, Vercel live, secrets rotation, full test re-run |

## C. Important security / operational concerns

1. Privileged direct SQL / RLS bypass risk if FE uses owner DB user  
2. Test session on previews when enabled  
3. Historical secret in git history (rotation NOT VERIFIED)  
4. Middleware/env example still referencing banned staging ref  
5. Production cutover not authorized  
6. Student service not runnable  

## D. Document maintenance

Update this handover when: env refs change, STU server is added, residual SQL reaches zero, Wave 11 starts, or a new canonical module ships. Prefer additive dated addenda over silent rewrites of evidence labels.
