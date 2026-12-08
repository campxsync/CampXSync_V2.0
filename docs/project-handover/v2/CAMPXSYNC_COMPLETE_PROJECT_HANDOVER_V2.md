# CampXSync Complete Project Handover V2.0

**Comprehensive Repository Audit, System Inventory, Operator Manual and Continuation Guide**

| Field | Value |
| --- | --- |
| Package | `docs/project-handover/v2/` |
| Date | 2026-12-07 |
| Primary product tip inspected | `origin/feature/java-backend-integration` @ `b7822ca19ccaaafce322b71c1270f1bba1878ebb` |
| Landing tip inspected | `feature/landing-page-redesign` @ `d7c9cc3f19c624fefc8061a2dcafb4b1a28fb406` |
| Working branch at write | `cursor/project-handover-manual-14bd` |
| Method | Read-only multi-branch Git inspection |
| Suites re-executed | **None** (no TEST-VERIFIED promotions) |
| Production / migrations touched | **None** |
| Prior docs preserved | Parent handover + 2026-12-07 gap supplement |

## Supporting documents

See [PROJECT_DOCUMENTATION_INDEX.md](./PROJECT_DOCUMENTATION_INDEX.md). Large inventories live in siblings 1–9 to avoid duplication.

---

# Executive summary

## What CampXSync is

CampXSync is a **multi-tenant college ERP and student lifecycle platform**: institutes contain colleges; colleges run academic, student, and administration desks; platform operators govern tenancy, identity, billing, and compliance. Target transactional path:

**UI (Next.js) → API Gateway (:8080) → Java domain microservices → Supabase PostgreSQL → Intelligence Layer (often not live).**

## What the entire platform contains (catalogue reality)

| Domain | Modules / artefacts | Runtime truth (honest) |
| --- | --- | --- |
| IADM | 01–08 | Services+UI on JAVA — Demo-verified **REPORTED** |
| CADM | 01–08 (+09 unassigned) | 01–06 & 08 present; **07 CONFLICTING / not implemented** |
| STM | 01–10 | Core services runnable on JAVA; statuses REPORTED |
| ACD | 01–10 | Services+college desks on JAVA; wave demos REPORTED; some residual FE SQL |
| FIN / EXM / HRM / CAM / OBE / AI / COMM | Schemas and/or empty stubs | **Not runtime-ready** |
| Mobile | Requirement | `.gitkeep` only |
| Public landing | Marketing/home UX | **Authoritative on LPR, not JAVA tip** |
| DB | 20 schemas + Scripts_V3.0 + 100+ incremental SQLs | Files VERIFIED on JAVA; **applied state NOT VERIFIED** |

## What is implemented vs operational

| Layer | Implemented (source exists) | Operational (safe to demo in DEV) |
| --- | --- | --- |
| Gateway + most ACD/STM/IADM/CADM services | YES on JAVA | YES with start_stack + DEV DB — **REPORTED**, not re-proven here |
| Expanded FE desks (131 pages) | YES on JAVA | Mostly; except CADM-07 link |
| Landing redesign | YES on LPR | Separate checkout |
| Finance/Exams/HRM/CAM/Mobile | NO / stubs | NO |
| Production | NO authorization | **NOT READY** |

## What remains incomplete (headline)

- Branch split (ERP vs landing).  
- CADM-07 phantom registry entry.  
- Real college reports, rooms, faculty HRM, exports.  
- Entire FIN/EXM/CAM product lines.  
- Residual direct DB access from Next.js.  
- Cross-tenant penetration testing.  
- Intelligence Layer live delivery.  
- Mobile clients.  

## What prevents a complete college demonstration

Cannot honestly demo end-to-end “full college ERP” (admin + academics + students + exams + fees + HR + comms + compliance desk) on one branch with all backends. A **constrained DEV demo spine** is possible — see [PROJECT_DEMO_AND_OPERATIONAL_READINESS.md](./PROJECT_DEMO_AND_OPERATIONAL_READINESS.md).

## What prevents production readiness

Wave 11 halt; forbidden production project; unverified applied migrations; residual SQL; missing penetration suite; export/secret/retention decisions; incomplete domains; CADM allowlists must stay empty-deny in prod.

## Owner decisions required (minimum)

1. System-of-record / merge plan for JAVA ↔ LPR.  
2. CADM-07: build vs withdraw registry/nav.  
3. HRM-01 / rooms / report definitions / IADM-05 export (many deferred 2026-12-05).  
4. ACD G-R04-01 cutover authorization.  
5. Production cutover authorization (only when gates pass).  

---

# Part 1 — Architecture

```mermaid
flowchart TB
  subgraph clients [Clients]
    WEB[Next.js ERP UI :3000]
    LAND[Public landing LPR line]
    MOB[Mobile NOT STARTED]
  end
  GW[API Gateway :8080 JWT+HMAC]
  subgraph java [Java services JAVA tip]
    IADM[IADM 8099-8106]
    CADM[CADM 8107-8112,8114]
    CADM7[CADM-07 8113 MISSING]
    STM[STM 8093-8098]
    ACD[ACD 8083-8092]
    LEG[Legacy ADM 8081-8082]
  end
  DB[(Supabase PostgreSQL DEV azul...)]
  INTEL[Intelligence Layer often liveEndpoint false]
  WEB --> GW
  LAND -.-> WEB
  MOB -.-> GW
  GW --> IADM
  GW --> CADM
  GW -.-> CADM7
  GW --> STM
  GW --> ACD
  GW --> LEG
  IADM --> DB
  CADM --> DB
  STM --> DB
  ACD --> DB
  LEG --> DB
  DB -.-> INTEL
  WEB -. residual @/lib/db .-> DB
```

### Multi-tenant model (DOCUMENTED)

Tenant (institute) → colleges → campuses/departments/programs → users via `iam.role_assignments` scoped institute/college/department. RLS + scope functions enforce row visibility when using intended DB roles.

### System-of-record boundaries

PostgreSQL is transactional SoR. Module ownership follows schemas (see database inventory). CADM must not invent shadow stores for domain masters (directory reads sources; rooms deferred to Facilities).

---

# Part 2 — Branch reconciliation

**No single integrated authoritative branch.** Details: [PROJECT_BRANCH_RECONCILIATION.md](./PROJECT_BRANCH_RECONCILIATION.md).

| Line | Role |
| --- | --- |
| `feature/java-backend-integration` | Deepest ERP implementation |
| `feature/landing-page-redesign` | Latest public landing |
| `cursor/project-handover-manual-14bd` | Documentation package |
| `main` | Stale Oct 2026 |

---

# Part 3 — Module implementation truth

Full register: [PROJECT_MODULE_IMPLEMENTATION_REGISTER.md](./PROJECT_MODULE_IMPLEMENTATION_REGISTER.md).

**Hard correction:** Parent handover’s LPR checkout understated JAVA (Scripts_V3.0 present; StudentApplication present; 131 pages). **Hard conflict:** CADM-07 registry “Built in DEV” vs missing service/UI.

---

# Part 4 — Screens, services, database

| Inventory | Link |
| --- | --- |
| Screens/routes | [PROJECT_SCREEN_AND_ROUTE_INVENTORY.md](./PROJECT_SCREEN_AND_ROUTE_INVENTORY.md) |
| Services/APIs | [PROJECT_SERVICE_AND_API_INVENTORY.md](./PROJECT_SERVICE_AND_API_INVENTORY.md) |
| Database/migrations | [PROJECT_DATABASE_AND_MIGRATION_INVENTORY.md](./PROJECT_DATABASE_AND_MIGRATION_INVENTORY.md) |

Port map (VERIFIED gateway/start_stack): UI 3000; GW 8080; ADM 8081–8082; ACD 8083–8092; STM 8093–8098; IADM 8099–8106; CADM 8107–8114 (8113 unwired to real service).

---

# Part 5 — Security & RBAC

See [PROJECT_SECURITY_AND_RBAC_AUDIT.md](./PROJECT_SECURITY_AND_RBAC_AUDIT.md).

Highlights: zero-trust client identity; allowlist-empty deny; R31 registrar canonical; residual FE SQL high risk; penetration suite outstanding; never print secrets.

---

# Part 6 — User & operator manual

See [PROJECT_USER_AND_OPERATOR_MANUAL.md](./PROJECT_USER_AND_OPERATOR_MANUAL.md) for workflows and screen cards. Unavailable domains explicitly marked.

---

# Part 7 — Pending work & demo readiness

- [PROJECT_PENDING_WORK_AND_DEPENDENCY_REGISTER.md](./PROJECT_PENDING_WORK_AND_DEPENDENCY_REGISTER.md)  
- [PROJECT_DEMO_AND_OPERATIONAL_READINESS.md](./PROJECT_DEMO_AND_OPERATIONAL_READINESS.md)

---

# Part 8 — Dependency & workflow maps

```mermaid
flowchart LR
  IADM01[IADM-01 Tenancy] --> CADM[CADM desks]
  IADM03[IADM-03 IAM] --> CADM
  IADM05[IADM-05 Export policy] -.->|blocks| EXP[CADM-06/08 export]
  IADM07[IADM-07 Controls] -.->|blocks| C07[CADM-07 CC-02]
  ACD01[ACD-01 Courses] --> C08[CADM-08 import]
  ACD01 --> HOD[HOD scope consumers]
  HRM[HRM-01 missing] -.->|blocks| C04F[CADM-04 faculty]
  FAC[Facilities missing] -.->|blocks| ROOMS[CADM-05 rooms]
  AUD[Shared audit] --> ALL[Privileged modules]
  STM[STM] <--> ACD[ACD attendance/roster]
```

```mermaid
sequenceDiagram
  participant U as User Browser
  participant FE as Next.js
  participant GW as Gateway :8080
  participant SVC as Java Service
  participant DB as Postgres RLS
  U->>FE: Login Supabase
  FE->>FE: resolve-role (may use SQL)
  U->>FE: Desk action
  FE->>GW: BFF with user JWT
  GW->>GW: Verify JWT + HMAC + route + rate limit
  GW->>SVC: Forward claims
  SVC->>DB: SET LOCAL ROLE + jwt claims
  DB-->>SVC: RLS-filtered rows
  SVC-->>FE: JSON
```

---

# Part 9 — Continuation guide for a new owner

1. Read `AGENTS.md` on JAVA tip + `docs/AGREEMENT_V2.1.md` if present.  
2. Read this V2 package index.  
3. Decide SoR branch (P-001).  
4. Run schema audit on DEV only (P-003).  
5. Fix CADM-07 honesty (P-002).  
6. Pick next story from `docs/prompts/NEXT_TASK.md` / owner backlog — one story at a time.  
7. Never promote REPORTED→done without fresh evidence.  
8. Keep production halt until security gates clear.

---

# Part 10 — Relationship to prior handover docs

| Document | Use |
| --- | --- |
| Parent V1 handover | Good LPR/MVP slice narrative; **incomplete vs JAVA** |
| Gap supplement 2026-12-07 | CADM-05…08 + Scripts location + CADM-07 conflict |
| **This V2** | Platform-wide SoR for takeover; prefer when conflicts arise |

---

# Final self-audit

| Question | Answer |
| --- | --- |
| Whole project not one module? | YES — IADM/CADM/STM/ACD/FIN/EXM/HRM/CAM/mobile/landing |
| Authoritative catalogue accounted? | YES — registry + schema-only domains |
| Relevant branches inspected? | YES — main, Dev1, JAVA, LPR, handover, Review, RBAC cursor |
| Conflicts reconciled? | YES — CADM-07, Scripts, StudentApplication, branch SoR |
| Frontends inventoried? | YES — Next, landing, frontend-web, mobile stub |
| Screens/routes? | YES — 131 URL inventory |
| Services/APIs? | YES — port map + stubs |
| Database architecture? | YES — 20 schemas + Scripts + incremental list |
| Security/RBAC? | YES |
| Workflows? | YES — available vs unavailable labeled |
| Operating instructions? | YES |
| Pending work consolidated? | YES |
| Demo blockers? | YES |
| Prior docs preserved? | YES |
| Secrets exposed? | NO |
| App/DB modified? | NO documentation-only under `docs/project-handover/v2/` |
| Commit/push? | NO (task forbade) |

**Residual honesty gaps (do not claim complete absolute knowledge):** live DEV schema apply set; live service health; every story CSV acceptance line; exact CI matrix on all branches; private owner blueprints on `D:\CampXSync\Documentation\...` not in git.

These are marked **NOT VERIFIED** rather than guessed.

## Appendix A — Registry snapshot with audit overlays

| Code | Name | Registry status | Audit overlay |
| --- | --- | --- | --- |
| IADM-01 | Institute & Tenant Lifecycle | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| IADM-02 | Platform Configuration | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| IADM-03 | Identity & Access Governance | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| IADM-04 | Subscription Billing & Entitlements | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| IADM-05 | Data Governance & Privacy | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| IADM-06 | Platform Analytics & Usage Insights | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| IADM-07 | Security & Compliance Governance | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| IADM-08 | Audit Health & Operations Oversight | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| CADM-01 | College Profile & Configuration | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| CADM-02 | College User Management | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| CADM-03 | College Roles & Access | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| CADM-04 | Student & Faculty Administrative Directory | Built in DEV | Source present on JAVA (except noted); status REPORTED |
| CADM-05 | Campus Resources & Operations | Built in DEV | Source present on JAVA (except noted); status REPORTED |
| CADM-06 | Reporting & Analytics | Built in DEV | Source present on JAVA (except noted); status REPORTED |
| CADM-07 | Audit & Compliance | Built in DEV (constrained V1) | CONFLICTING — service/UI absent |
| CADM-08 | Integration & Data Sync | Built in DEV (first real integration live in non-prod) | Source present on JAVA (except noted); status REPORTED |
| CADM-09 | College Operations Module 09 (unassigned) | Not started | NOT STARTED (stub/unassigned) |
| STM-01 | Student Core Profile & Registry | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| STM-02 | Admissions & Application Management | Built in DEV | Source present on JAVA (except noted); status REPORTED |
| STM-03 | Student Enrolment & Registration | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| STM-04 | Student Lifecycle Management | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| STM-05 | Guardian & Relationships | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| STM-06 | Student Documents | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| STM-07 | Student Account Provisioning | Built in DEV | Source present on JAVA (except noted); status REPORTED |
| STM-08 | Student Academic History | Built in DEV | Source present on JAVA (except noted); status REPORTED |
| STM-09 | Student Service Requests | Built in DEV | Source present on JAVA (except noted); status REPORTED |
| STM-10 | Student Portal & Experience | Demo-verified | Source present on JAVA (except noted); status REPORTED |
| ACD-01 | Course Management | Built in DEV (bulk-import contract published; CADM-08 consumer live non-prod) | Source present on JAVA (except noted); status REPORTED |
| ACD-02 | Curriculum Management | Built in DEV | UI `/college/curricula` EXISTS — registry “no UI” CONFLICTING |
| ACD-03 | Subject Management | Built in DEV | UI `/college/subjects` EXISTS — registry gap CONFLICTING |
| ACD-04 | Batch Management | Built in DEV | Source present on JAVA (except noted); status REPORTED |
| ACD-05 | Timetable Management | Built in DEV | Source present on JAVA (except noted); status REPORTED |
| ACD-06 | Attendance Management | Built in DEV | Source present on JAVA (except noted); status REPORTED |
| ACD-07 | Academic Calendar | Built in DEV | UI `/college/academic-calendar` EXISTS — registry gap CONFLICTING |
| ACD-08 | Learning Resources | Built in DEV | UI `/college/learning-resources` (not CADM-05 resources) |
| ACD-09 | Assessment Mapping | Built in DEV | UI `/college/assessments` EXISTS — registry gap CONFLICTING |
| ACD-10 | Academic Reporting & Analytics | Built in DEV | Source present on JAVA (except noted); status REPORTED |
| ADM-01 | Institute Admin (Legacy/Shared IAM) | Built in DEV | Source present on JAVA (except noted); status REPORTED |
| ADM-02 | College Admin (Legacy) | Built in DEV | Source present on JAVA (except noted); status REPORTED |
| API-GATEWAY | API Gateway | Built in DEV (data-movement rate limiter verified) | Source present on JAVA (except noted); status REPORTED |
| AI-01 | AI Service | Not started | NOT STARTED (stub/unassigned) |
| COMM-01 | Notification Service | Not started | NOT STARTED (stub/unassigned) |
| EXAM-01 | Examination Service | Not started | NOT STARTED (stub/unassigned) |
| FAC-01 | Faculty Service | Not started | NOT STARTED (stub/unassigned) |
| IDN-01 | Identity Service (Legacy placeholder) | Not started | NOT STARTED (stub/unassigned) |

## Appendix B — Quick port cheat sheet

`3000` UI · `8080` GW · `8081–8082` legacy ADM · `8083–8092` ACD · `8093–8098` STM · `8099–8106` IADM · `8107–8112` CADM-01…06 · `8113` CADM-07 **missing** · `8114` CADM-08

**Not auto-started by `start_stack`:** `8082`, `8094`, `8095`, `8097`.

## Appendix C — Explore-agent corroboration (2026-12-07)

Follow-up folded findings from [DB and branch reconciliation](bc-be08fb9e-d697-5d63-8b92-d55d64cd958e), [JAVA screens and RBAC inventory](bc-09d8d1b6-d78e-5ecd-98b9-13e393f1e08f), and [JAVA branch services inventory](bc-64ce47eb-1c36-5b64-ba76-7bbc59cf5e8b):

- Branch ahead/behind matrix and Scripts_V3.0 sizes confirmed; `Documentation/DatabaseDesign` absent on JAVA and LPR.
- Registry “no UI” for ACD-02/03/07/08/09 **conflicts** with existing `page.tsx` routes (ACD-08 UI = `/college/learning-resources`, not CADM-05 resources).
- JAVA vs LPR: 131 vs 21 pages; public `/` login redirect vs public landing; 12-role vs 4-role nav/resolve-role.
- `start_stack` omits ADM-02 and STM-02/03/05; `platform/*` empty; `logger/` real; no `intelligence/` tree.
