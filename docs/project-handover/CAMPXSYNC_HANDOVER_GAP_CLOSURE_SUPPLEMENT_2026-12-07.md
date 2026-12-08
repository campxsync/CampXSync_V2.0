# CampXSync Handover — Gap Closure Supplement

| Field | Value |
| --- | --- |
| **Document** | `docs/project-handover/CAMPXSYNC_HANDOVER_GAP_CLOSURE_SUPPLEMENT_2026-12-07.md` |
| **Date** | 2026-12-07 |
| **Parent document (preserved)** | `docs/project-handover/CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md` |
| **Purpose** | Close independent-review gaps: branch reconciliation, CADM-05…08, screens, detailed manuals, DB rebuildability, corrected pending register |
| **Method** | Read-only inspection of `origin/feature/java-backend-integration` (@ `b7822ca1`) vs `origin/feature/landing-page-redesign` (@ `d7c9cc3f`) and parent handover; **no checkout switch, merge, app code change, migration, commit, or push** |
| **Working branch at write time** | `cursor/project-handover-manual-14bd` (based on landing-page-redesign + handover commits) |

## Evidence labels

| Label | Meaning |
| --- | --- |
| **VERIFIED** | Confirmed by inspecting git objects / trees on named refs this session |
| **DOCUMENTED** | Stated in branch documentation |
| **REPORTED** | Claimed in registries/reports with test counts; not re-executed here |
| **CONFLICTING** | Registry/docs disagree with source tree |
| **NOT VERIFIED** | Not independently confirmed live |
| **BLOCKED** | Explicit hold / missing dependency |
| **OWNER DECISION REQUIRED** | Needs CampXSync owner judgment |

---

## How to use this supplement with the parent handover

1. Keep the parent handover as the baseline for the **landing-page-redesign / MVP vertical-slice** world.
2. Treat **this supplement** as authoritative for work that exists on **`feature/java-backend-integration`** and was **missing** from the parent inspection checkout.
3. Where labels conflict, prefer **VERIFIED source tree** over `MODULE_STATUS_REGISTRY.csv` claims.

```mermaid
flowchart LR
  LPR[feature/landing-page-redesign<br/>MVP UI + Waves 0-10 baseline]
  HANDOVER[cursor/project-handover-manual-14bd<br/>parent handover doc]
  JAVA[feature/java-backend-integration<br/>+411 commits / ~5396 file deltas]
  LPR --> HANDOVER
  JAVA -.->|NOT merged into LPR<br/>inspect via git show/ls-tree| SUPP[This supplement]
```

---

# 1. Branch reconciliation

## 1.1 Refs compared (VERIFIED)

| Ref | Tip SHA (this session) | Notes |
| --- | --- | --- |
| `origin/feature/landing-page-redesign` | `d7c9cc3f19c624fefc8061a2dcafb4b1a28fb406` | Public landing redesign; parent handover base |
| `origin/feature/java-backend-integration` | `b7822ca19ccaaafce322b71c1270f1bba1878ebb` | CADM/IADM/STM/RBAC/ACD desks; **freshly fetched** |
| Merge-base | `87b85c1bae70c67cd52e1538fe7dba26f7733359` | Shared ancestor (ACD-01 RLS era) |

## 1.2 Quantitative delta (VERIFIED `git diff` / `rev-list`)

| Metric | Value |
| --- | --- |
| Commits on JAVA not in LPR | **411** |
| Commits on LPR not in JAVA | **11** (landing redesign series) |
| Files changed LPR…JAVA | **5396** (`4623` added, `651` renamed, `106` modified, `16` deleted) |
| Approx insertions | **+503,438** / **-6,379** |

**Conclusion:** The parent handover described a **real but incomplete project slice**. The bulk of college-admin (CADM), institute-admin (IADM), student (STM), RBAC, stitch designs, and bootstrap SQL live on **`feature/java-backend-integration`**, not on `feature/landing-page-redesign`.

## 1.3 Major content present on JAVA and absent from LPR (VERIFIED path samples)

| Area | On JAVA | On LPR / parent handover checkout |
| --- | --- | --- |
| `database/migrations/Scripts_V3.0/` (full bootstrap DDL) | **Present** | **Absent** |
| CADM migrations `20261204*` / `20261207*` | Present | Absent |
| `docs/cadm/cadm-01` … `cadm-06`, `cadm-08` | Present | Absent |
| `docs/MODULE_STATUS_REGISTRY.csv` | Present | Absent |
| `services/administration-services/cadm-0{1-6,8}-*` + IADM-01…08 | Present | Absent |
| `services/student-services/` | Present | Absent (only older `services/student-service`) |
| `docs/design/stitch/**` | Present | Absent |
| `scripts/dev/start_stack.ps1` | Present | Absent |
| Expanded `frontend` college/platform/institution desks | **131** `page.tsx` | **21** `page.tsx` |
| Public `home/` + `sites/public-landing/` redesign | Limited / older | **Present** (LPR-only commits) |
| `frontend-web/` Vite prototype | Present on JAVA | Also appears in LPR-only diff side — treat as historical prototype |

## 1.4 LPR-only work missing from JAVA (VERIFIED)

Landing redesign commits (11), including college-record home publish, Cloudflare public-landing build fixes, restyle PR #7. Operators must **not** assume JAVA tip includes the latest public landing.

## 1.5 Operational implication (OWNER DECISION REQUIRED)

| Question | Implication |
| --- | --- |
| Which branch is the “system of record” for product demos? | **OWNER DECISION REQUIRED** — JAVA for CADM/IADM/STM desks; LPR for latest public landing |
| Should branches be merged? | **Out of scope** for this task; do not merge without owner plan |
| Can parent handover alone rebuild current college product? | **No** — missing Scripts_V3.0, CADM services, most screens |

---

# 2. CADM reconciliation (CADM-05 … CADM-08)

Canonical naming on JAVA: **CADM-**\* (College Admin Module). Parent handover’s “ADM-02 / CADM” alias understated this suite.

**Authoritative status source preference:** close-out/build reports + **source tree** > `docs/MODULE_STATUS_REGISTRY.csv` when they conflict.

## 2.1 Role codes used in CADM (DOCUMENTED in RBAC matrix v3 + build reports)

| Code | Plain name | CADM relevance |
| --- | --- | --- |
| **R04** | College Admin | Primary CADM manager |
| **R05** | Principal | Viewer / limited manage (CADM-08 import starter) |
| **R08** | Head of Department | Scoped viewer; department contract via ACD-01 |
| **R31** | Registrar | Viewer on CADM-05/06/07 matrix; CADM-08 allowlist **excludes** R31 until import contract (owner decision 4) |
| R03 / R10 / others | Institution Admin / Faculty / … | Typically denied on CADM desks |

Matrix excerpt (**DOCUMENTED** `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` on JAVA):

| Service | R04 | R05 | R08 | R31 |
| --- | --- | --- | --- | --- |
| CADM-05 Campus Resources | M provisional | V | V | V |
| CADM-06 Reporting & Analytics | M/E college | V/E | V/E dept | V/E |
| CADM-07 Audit & Compliance | V/W college\* | V | V | V |
| CADM-08 Integration & Data Sync | M college | V | — | V/I where assigned |

\*Matrix W for compliance records/evidence — **not** rewrite of append-only audit log.

---

## 2.2 CADM-05 — Campus Resources & Operations

| Field | Evidence |
| --- | --- |
| Status | **Built in DEV** — REPORTED close-out 2026-12-04; service tree **VERIFIED** |
| Service | `services/administration-services/cadm-05-campus-resources-service` **:8111** |
| Gateway | `/api/v1/cadm/05` → `:8111` (**VERIFIED** `GatewayConfig`) |
| UI | `/college/resources`, `/college/resources/campuses/[id]` (**VERIFIED** pages exist) |
| BFF | `/api/college/resources` (**VERIFIED**) |
| Migration | `database/migrations/20261204180000_cadm05_foundation_keys_and_iadm01_campus_read.sql` |
| Allowlist | `CAMPX_CADM05_ALLOWLIST` (empty = deny all) |
| Stories | 36 total: **28 Demo-verified / 5 Partial / 3 HELD** (CLOSE_OUT_REPORT) |
| Shared audit | Live `audit.log_event` write/read-back **REPORTED** |
| Stitch designs | `docs/design/stitch/cadm-05/` s01–s03 + MATCH_REPORT (**VERIFIED**) |
| Headed proof | `docs/cadm/cadm-05/evidence/headed/` including **`07_r31_registrar.png`** |

### HELD / Partial / blockers (from CLOSE_OUT — DOCUMENTED)

| Item | State | Unblock |
| --- | --- | --- |
| US-011 / US-013 room search/detail | **HELD** | Room-owning service contract (Facilities) |
| US-020 decommissioned view | **HELD** | Schema status `DECOMMISSIONED` |
| US-018 operational availability | **Partial** | Source field OPEN/CLOSED/OUT_OF_SERVICE |
| US-014/016 Principal/Registrar rooms | **Partial** | Depends on room contract |
| US-029 gateway rate limit | **Partial** | Later partially addressed by gateway data-movement limiter work (CADM-08 era) — **NOT VERIFIED** as closing US-029 specifically |
| Missing DEV personas | **Partial** | R07,R24,R28,R34,R35,R38,R39 in `.env.audit` |

**Owner default 2026-12-05 (DOCUMENTED):** do **not** build rooms ownership now; keep read-only campuses; rooms/availability stay HELD/Partial.

---

## 2.3 CADM-06 — Reporting & Analytics

| Field | Evidence |
| --- | --- |
| Status | **Built in DEV (constrained)** — BUILD_REPORT 2026-12-04; service **VERIFIED** |
| Service | `cadm-06-reporting-service` **:8112** |
| Gateway | `/api/v1/cadm/06` |
| UI | `/college/reports` (**VERIFIED**) |
| BFF | `/api/college/reports` |
| Migration | `20261204200000_cadm06_foundation_keys_and_schema.sql` (`cadm06.*` + FORCE RLS) |
| Allowlist | `CAMPX_CADM06_ALLOWLIST` (demo often `R04,R05,R08,R31`) |
| Catalogue | Ships **empty** real registry; synthetic fixture DEV-only |
| Export | Denied until IADM-05 policy — owner decision 2026-12-05 / CADM-08 decision 2 |
| CR-01/02/03 real reports | **HELD** (US-036…038) |
| Shared audit | **REPORTED** proven |
| Stitch designs for CADM-06 | **NOT FOUND** under `docs/design/stitch/cadm-06` (**VERIFIED** absence) |

---

## 2.4 CADM-07 — Audit & Compliance (**CRITICAL CONFLICT**)

| Claim source | Claim | Source-tree verification (this session) |
| --- | --- | --- |
| `docs/MODULE_STATUS_REGISTRY.csv` | “Built in DEV (constrained V1)”, service `:8113`, UI `/college/audit-compliance`, BFF, STEP0/BUILD_REPORT, 19/19 tests | **CONFLICTING** |
| User stories CSV | Full constrained-V1 story set including fixture Demo-verified language | **VERIFIED** file `docs/user-stories/CADM-07_User_Stories.csv` |
| `services/.../cadm-07-audit-compliance-service` | Implied by registry + `start_stack.ps1` | **ABSENT** (`git cat-file` fatal) |
| `docs/cadm/cadm-07/BUILD_REPORT.md` / `STEP0_REPORT.md` | Cited by registry | **ABSENT** |
| `frontend/.../college/audit-compliance/page.tsx` | Cited by registry + nav | **ABSENT** |
| BFF `/api/college/audit-compliance` | Cited | **NOT FOUND** in tree listing |
| Gateway `/api/v1/cadm/07` → `:8113` | Present | **VERIFIED** |
| Middleware allowlist guard for `/college/audit-compliance` | Present | **VERIFIED** |
| `start_stack.ps1` launch block for CADM-07 | Present (skips if classpath missing) | **VERIFIED** |
| Nav entries (college_admin / registrar / principal) → `/college/audit-compliance` | Present | **VERIFIED** — **broken link** until page exists |

### Honest status (evidence-based)

| Classification | Statement |
| --- | --- |
| **PARTIALLY IMPLEMENTED (wiring only)** | Gateway route, middleware guard, start_stack stub, nav links, allowlist env `CAMPX_CADM07_ALLOWLIST` |
| **NOT STARTED (product implementation)** | Service module, UI page, BFF, durable/fixture runtime, STEP0/BUILD reports |
| **DOCUMENTED intent** | User stories CSV (commit `e0aaff55`); matrix row; blueprint paths cited as external `D:\CampXSync\Documentation\CollegeAdminModule\...` (**NOT IN REPO** — stories note Blueprint V1.1 NOT FOUND) |
| **Registry row** | Treat as **unreliable / aspirational** until service+reports exist |

### Intended CADM-07 capabilities (from stories — DOCUMENTED, not implemented)

| Candidate | Intent | Constrained V1 posture |
| --- | --- | --- |
| CC-01 College Audit Event Search & Detail | Read shared `audit.*` via contract | Real path **HELD** until contract READY; fixture intended |
| CC-02 Published Control Checklist | Read IADM-07 controls | Real path **HELD** |
| CC-03 Evidence Submission | Evidence storage workflow | **PARK/HELD** — storage owner TBC |
| CC-04 Remediation Tracking | Remediation workflows | **PARK/HELD** |
| Shared Audit integration | Append-only; CADM-07 must not mutate events | Required by stories |
| R31 | Eligible viewer on allowlist matrix | Intended; no UI to exercise |

**Do not invent operating instructions for CADM-07 desks** — UI/service missing.

---

## 2.5 CADM-08 — Integration & Data Sync

| Field | Evidence |
| --- | --- |
| Status | **Built in DEV**; first real integration live in non-prod — REPORTED 2026-12-07; service **VERIFIED** |
| Service | `cadm-08-integration-service` **:8114** |
| Gateway | `/api/v1/cadm/08` + data-movement rate-limit groups (**VERIFIED** routes; limiter REPORTED) |
| UI | `/college/integrations` (**VERIFIED**) |
| BFF | `/api/college/integrations` |
| Migration | `20261207180000_cadm08_foundation_keys_and_schema.sql`, `20261207193000_cadm08_principal_import_grant.sql` |
| History table | `cadm08.operation_history` FORCE RLS — REPORTED |
| First real flow | `ACD01_COURSE_CATALOGUE_IMPORT` — Principal **R05** starts; College Admin **R04** sees plain denial for catalogue import manage — REPORTED headed proofs |
| Allowlist (non-prod) | **R04,R05** only (`CAMPX_CADM08_ALLOWLIST`); **R31 denied** until import contract — owner decision 4 |
| History save | ON in non-prod via `CAMPX_CADM08_HISTORY_SAVE`; production default OFF |
| REAL_FLOWS | ON in non-prod start_stack |
| Stitch designs | **NOT FOUND** under `docs/design/stitch/cadm-08` |
| Evidence | Extensive headed PNGs/webm under `docs/cadm/cadm-08/evidence/` including R31 denial shots |

### Owner decisions applied 2026-12-07 (DOCUMENTED `CADM08_OWNER_DECISIONS_2026-12-07.md`)

1. History save approved **non-prod only**  
2. CADM-06 is single export owner (CADM-08 export stays disabled; IADM-05 policy not built)  
4. Allowlist R04+R05 non-prod; R31 waits  

### Remaining owner blockers (DOCUMENTED)

1. First destination import contract publisher (beyond course catalogue)  
2. Secret-management facility for connectors  
3. IADM-05 EXPORT policy path  
4. History retention policy (prod history stays off)  
5. Rate/burst defaults confirmation; file-type scanner; STU/subject imports unbuilt  

---

## 2.6 Shared Audit & evidence/remediation summary

| Topic | CADM-05 | CADM-06 | CADM-07 | CADM-08 |
| --- | --- | --- | --- | --- |
| Shared audit write/read | REPORTED live | REPORTED live | **Intended**; implementation **ABSENT** | REPORTED in integration flows |
| Evidence storage | N/A | N/A | CC-03 **HELD/PARK** | Secrets/files carry-over |
| Remediation workflows | N/A | N/A | CC-04 **HELD/PARK** | N/A |
| Export | N/A | Denied pending IADM-05 | No export keys in V1 stories | Disabled; CADM-06 owns |

---

# 3. Additional / reconciled screen inventory

## 3.1 Counting method

| Checkout | `page.tsx` count (VERIFIED) |
| --- | --- |
| `feature/landing-page-redesign` | **21** (parent handover) |
| `feature/java-backend-integration` | **131** |

Parent handover remains valid for its 21 routes. Below adds **JAVA-only** desks critical to CADM-05…08 and notes design vs operational state.

## 3.2 CADM-05…08 screens (JAVA)

| Module | Screen | Route | Source (JAVA) | Design | Implemented UI | Integrated (Gateway/BFF) | Operational (headed/live) | Roles |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| CADM-05 | Resources overview | `/college/resources` | `.../resources/page.tsx` | Stitch s01 **VERIFIED** | VERIFIED | VERIFIED | REPORTED 14/14 headed | Allowlist (often R04/R05/R08/R31) |
| CADM-05 | Campus detail | `/college/resources/campuses/[id]` | `.../campuses/[id]/page.tsx` | Stitch s02 | VERIFIED | VERIFIED | REPORTED | Same |
| CADM-05 | Rooms / decommissioned tabs | query tabs on resources | Shell components | Stitch s03 HELD states | Partial UI possible | Partial | **HELD** rooms | Same |
| CADM-06 | Reports desk | `/college/reports` | `.../reports/page.tsx` | No stitch folder | VERIFIED | VERIFIED | REPORTED headed | Allowlist |
| CADM-07 | Audit & Compliance desk | `/college/audit-compliance` | **MISSING page** | NOT FOUND | **NOT STARTED** | Gateway/middleware only | **NOT OPERATIONAL** | Nav lists R04/R05/R31 — broken |
| CADM-08 | Integrations desk | `/college/integrations` | `.../integrations/page.tsx` | No stitch folder | VERIFIED | VERIFIED | REPORTED headed + course-import | R04/R05 allowlist; R31 denied |

## 3.3 Historical / design assets to associate (JAVA `docs/design/stitch`)

| Pack | Status |
| --- | --- |
| `docs/design/stitch/cadm-01` … `cadm-02` (+ more CADM packs) | Design HTML/PNG present — map to CADM-01/02 desks (outside 05–08 but missing from parent handover) |
| `docs/design/stitch/cadm-05` | Design + MATCH_REPORT vs live |
| `docs/design/stitch/acd-wave-a`…`d` | ACD desk designs |
| Parent `docs/trial/screenshots/` | Still valid for MVP login/platform/college/faculty on LPR/trial era |

## 3.4 Broader JAVA screen families missing from parent handover (inventory pointer)

Not exhaustively manualized here; operators must open JAVA tree:

- `/college/users/**`, `/college/access/**`, `/college/directory/**`, `/college/profile`, `/college/admissions/**`, `/college/enrollment`, `/college/lifecycle`, `/college/documents`, `/college/guardians`, `/college/account-provisioning`
- `/college/courses`, `/subjects`, `/curricula`, `/assessments`, `/academic-calendar`, `/academic-analytics`, `/learning-resources`
- `/institution/**`, expanded `/platform/**`
- Role-specific nav: `registrar`, `principal`, `dean`, `system_admin`, `auditor`, `institution_admin` in `nav-config.ts`

**Classification:** Implemented-to-varying-degrees on JAVA (**VERIFIED** routes exist); operational status per `MODULE_STATUS_REGISTRY.csv` / module reports — **re-verify before demo**.

---

# 4. Detailed user-manual gaps (screen-by-screen for available CADM apps)

> Scope: practical steps for **available** CADM-05/06/08 desks on JAVA + DEV stack.  
> **CADM-07 omitted as operational manual** (UI/service absent).  
> Passwords: retrieve from approved vault / `.env.audit` — **never printed here**.

## 4.0 Preconditions (all CADM desks)

| Step | Action | Expected |
| --- | --- | --- |
| 1 | Work from **`feature/java-backend-integration` tip** (or a tree that contains `administration-services`) | CADM sources present |
| 2 | Configure authorized **DEV** Supabase ref only (`azulbaxszsqxymqmlwfe` per reports) | Matches AGENTS safety |
| 3 | Run `scripts/dev/start_stack.ps1` (Windows) or equivalent launches for Gateway `:8080`, needed CADM ports, Next `:3000` | Health endpoints answer |
| 4 | Set allowlist envs as required (`CAMPX_CADM05_ALLOWLIST`, `CAMPX_CADM06_ALLOWLIST`, `CAMPX_CADM08_ALLOWLIST`) | Empty deny-all |
| 5 | Login via ERP `/login` with role persona | Lands on role home |

**Common errors:** wrong branch (LPR) → routes 404; empty allowlist → access-denied; Gateway down → BFF 502; CADM-07 nav click → **404** (known gap).

---

## 4.1 CADM-05 — Campus Resources (`/college/resources`)

### Roles

| Role | Typical access |
| --- | --- |
| R04 College Admin | Overview + campus detail (rooms HELD) |
| R05 Principal | View campuses (**Partial** rooms) |
| R08 HOD | View per allowlist |
| R31 Registrar | View campuses (**Partial** rooms) — headed `07_r31_registrar.png` |
| Others | Denied if not on allowlist |

### Navigation

Sidebar → **Campus resources** / open `/college/resources` (exact label may vary; href VERIFIED).

### Fields / actions (overview)

| Control | Purpose | Validation | Expected result |
| --- | --- | --- | --- |
| Search | Find campuses | Server-side college scope | Filtered list; cross-college denied |
| Open campus | Detail | Valid campus id in college | `/college/resources/campuses/[id]` |
| Rooms tab | Room search | **HELD** without room owner | Honest unavailable / held messaging (stitch s03) |
| Decommissioned tab | Separate decommissioned view | **HELD** (no status) | Held state |

### Verify success

- Headed RESULTS.json style proofs under `docs/cadm/cadm-05/evidence/headed/`  
- Denied roles see denial (R03/R10 headed)  
- Audit denial events when applicable (REPORTED)

### Troubleshooting

| Symptom | Likely cause | Recovery |
| --- | --- | --- |
| Immediate deny | Empty allowlist / wrong role | Set `CAMPX_CADM05_ALLOWLIST` |
| Rooms empty/held | Expected HELD | Do not invent rooms |
| Slow list | Live p95 ~469ms REPORTED | Check IADM-01 campus API + DB |

---

## 4.2 CADM-06 — Reporting (`/college/reports`)

### Roles

R04 (manage settings), R05/R08/R31 (view/run own history per rules) when allowlisted.

### Navigation

Open `/college/reports`.

### Fields / actions

| Control | Purpose | Validation | Expected |
| --- | --- | --- | --- |
| Available reports / dashboard | Catalogue | Real catalogue **empty** by design | Message: no reports published |
| Synthetic fixture (DEV) | Test run path | Fixture flag / DEV only | Bannered synthetic report |
| Run report | Synchronous run | Params validated | Results page / no-data / unavailable states |
| Enable/disable report | College Admin | Cannot enable owner-disabled | Toggle persists metadata |
| Arrange cards | Dashboard layout | Restore default available | Layout saved |
| Export | Review gate | **Denied** without IADM-05 | Controlled denial screen |
| Scheduled reports | Future | Not enabled | “Not enabled” |
| Run history | Metadata only | R04 all / viewers own | History list; FORCE RLS |

### Verify success

- Empty catalogue message without synthetic  
- Synthetic success/no-data/unavailable paths in headed evidence  
- Export denial screenshot path in BUILD_REPORT  

### Troubleshooting

| Symptom | Cause | Recovery |
| --- | --- | --- |
| Expect CR-01 data | HELD | Owner must publish definitions + source contracts |
| Export button hopes | Policy missing | Correct denial — do not bypass |
| R08 cannot run dept report | Dept scope / unpublished defs | Carry-over until CR published |

---

## 4.3 CADM-08 — Integrations (`/college/integrations`)

### Roles (non-prod after owner decisions)

| Role | Expected |
| --- | --- |
| R04 | Overview; history; **catalogue import manage denied** (plain denial); fixture/history behaviors per flags |
| R05 Principal | View; **start course catalogue import** validate/commit when REAL_FLOWS on |
| R31 | **Denied** on allowlist R04,R05 |
| R08/R10/… | Denied |

### Navigation

Sidebar → **Integrations** → `/college/integrations`.

### Course catalogue import workflow (available real flow)

| Step | Actor | Action | Expected |
| --- | --- | --- | --- |
| 1 | R05 | Open integrations | Principal view |
| 2 | R05 | Choose course catalogue import | Intake UI |
| 3 | R05 | Validate file/payload via Gateway → ACD-01 bulk validate | Validation report |
| 4 | R05 | Commit import | ACD-01 bulk import; DRAFT courses; shared audit COURSE_BULK_IMPORT |
| 5 | R04 | Attempt manage/catalogue | Plain denial (by design) |
| 6 | R04/R05 | History | Metadata-only rows if historySave on; college isolated |

### Verify success

- `docs/cadm/cadm-08/evidence/course-import/headed/RESULTS.json`  
- Owner-decisions headed RESULTS (R31 denied, history saved, export still disabled)  
- Unit suites REPORTED 34–39 passing on tip era  

### Troubleshooting

| Symptom | Cause | Recovery |
| --- | --- | --- |
| R31 cannot enter | Allowlist | Expected until owner extends |
| Import fails | REAL_FLOWS off / ACD-01 down / rate limit | Enable flags; start `:8083`; check gateway limiter |
| Secrets needed for connectors | No secret facility | **BLOCKED** — owner facility |
| Export | Owned by CADM-06 / IADM-05 | Remains disabled |

---

## 4.4 Parent-handover MVP manuals

Still apply for LPR/trial path (`/college/attendance`, `/faculty/*`, etc.) — see parent §§10–12. On JAVA those screens may be expanded; re-verify allowlists and gateway ports before demo.

---

# 5. Database rebuildability gaps

## 5.1 Bootstrap SQL — found authoritative in-repo location (VERIFIED on JAVA)

| Item | Location on `feature/java-backend-integration` |
| --- | --- |
| Bootstrap pack | **`database/migrations/Scripts_V3.0/`** |
| Scripts | `00_extensions_schemas.sql` → `10_early_helpers.sql` → `20_tables.sql` → `30_foreign_keys.sql` → `40_functions.sql` → `45_partitions.sql` → `50_triggers.sql` → `55_scope_functions.sql` → `60_rls.sql` → `70_views.sql` → `75_grants.sql` → `80_seed.sql` → `85_auth_hook.sql` |
| Companion | `README.md`, `collection_mapping.csv`, `rbac_*.csv`, `test_rbac.sql`, `conc_rbac.sh` |
| Parent handover gap | Pack **absent** on LPR / handover checkout — now explained |

**README critical warning (DOCUMENTED):** tested on **local PostgreSQL 16 with stubbed Supabase auth**; **“Never run on a real Supabase project”** without staging discipline. Use authorized non-prod only with owner approval.

## 5.2 External documentation archives (DOCUMENTED paths — NOT IN GIT)

Cited by CADM build reports (Windows owner machine):

- `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-06_Reporting_Analytics_Blueprint_V1.1.md`
- `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-06_v1.1_Change_log_and_Carry_Over.md`
- Similar CADM-07 blueprint paths — stories say **NOT FOUND** in repo

**OWNER DECISION REQUIRED:** publish/archive these into git or a controlled document store and link from `docs/`.

## 5.3 Safe rebuild checklist (documentation only — **DO NOT EXECUTE** here)

1. Choose **local Postgres 16** lab **or** owner-approved non-prod Supabase (never production `ekspahbsbwdpraaqfqui`).  
2. Obtain JAVA branch tree including `Scripts_V3.0`.  
3. Apply bootstrap scripts **in README order** (owner-supervised).  
4. Enable `iam.custom_access_token_hook` in Auth settings.  
5. Create tenant; `iam.resync_system_roles()` after template changes.  
6. Create first profile + TENANT_ADMIN via privileged bootstrap process.  
7. `sys.ensure_partitions(3)` before audited writes.  
8. Apply **incremental** migrations under `database/migrations/202611*` and `202612*` **only after** reviewing each and confirming target.  
9. Prefer `campx_app_server` / least-privilege roles for app runtime (G1 lineage).  
10. Seed DEV personas via approved scripts — not production data.  
11. Start stack; verify Gateway health and one CADM desk.  

**Rollbacks:** paired `*_rollback__*` files exist for many incremental migrations — still require owner approval.

## 5.4 What remains NOT VERIFIED for rebuild

- Whether Scripts_V3.0 has been applied verbatim to `azulbaxszsqxymqmlwfe`  
- Drift between bootstrap and later CADM/IADM migrations  
- Completeness of secret/env templates for all 8107–8114 services  

---

# 6. Corrected pending-work register (addendum)

Supplements parent §18. Prefer these where they refine CADM/DB/branch gaps.

| ID | Module | Feature/Task | Required outcome | Current state | Blocker | Dependencies | Priority |
| --- | --- | --- | --- | --- | --- | --- | --- |
| G-001 | Branches | Choose SoR branch / merge plan | Single demoable line including landing + CADM | OWNER DECISION REQUIRED | Dual branch divergence | LPR ↔ JAVA | CRITICAL |
| G-002 | Docs | Re-baseline parent handover against JAVA tip | Whole-project truth | PARTIALLY IMPLEMENTED (this supplement) | — | G-001 | CRITICAL |
| G-003 | CADM-07 | Implement service+UI+BFF+reports or fix registry | Honest status | **CONFLICTING** — wiring without implementation | Blueprints missing in repo | Shared audit, IADM-07 | CRITICAL |
| G-004 | CADM-07 | Remove or hide nav link until page exists | No 404 | VERIFIED broken nav | G-003 | frontend nav | HIGH |
| G-005 | CADM-07 | CC-01 real shared-audit search | College audit search | BLOCKED / HELD | Audit read contract | Shared audit | HIGH |
| G-006 | CADM-07 | CC-02 checklist | Controls checklist | BLOCKED / HELD | IADM-07 contract | IADM-07 | HIGH |
| G-007 | CADM-07 | CC-03 evidence storage | Evidence workflow | BLOCKED / PARK | Storage owner | DOC/Storage | HIGH |
| G-008 | CADM-07 | CC-04 remediation | Remediation tracking | BLOCKED / PARK | Workflow owner | — | MEDIUM |
| G-009 | CADM-05 | Room-owning service | Room desks | HELD | Owner Facilities decision (deferred 2026-12-05) | core.rooms | MEDIUM |
| G-010 | CADM-05 | DECOMMISSIONED + availability fields | Honest statuses | HELD/Partial | Schema + owner | CADM-05 | MEDIUM |
| G-011 | CADM-06 | Publish CR-01/02/03 | Real reports | HELD | Owner definitions + source contracts | CADM-02/04 | HIGH |
| G-012 | CADM-06 / IADM-05 | Export policy | Real export | HELD | IADM-05 EXPORT | CADM-06 | HIGH |
| G-013 | CADM-08 | Extend allowlist / R31 import | Registrar integrations | OWNER DECISION REQUIRED | Import contract | CADM-08 | MEDIUM |
| G-014 | CADM-08 | Secret facility | Connector secrets | BLOCKED | Owner facility | CADM-08 | HIGH |
| G-015 | CADM-08 | History retention (prod) | Prod historySave | BLOCKED | IADM-05 retention | CADM-08 | HIGH |
| G-016 | CADM-08 | STU/subject import adapters | More integrations | NOT STARTED | Contracts | ACD/STM | MEDIUM |
| G-017 | DB | Ensure Scripts_V3.0 on operator machines | Rebuildability | VERIFIED on JAVA; absent on LPR | Branch SoR | G-001 | CRITICAL |
| G-018 | DB | External Documentation archive ingestion | Blueprints in git/vault | NOT VERIFIED / missing | Owner archive | CADM docs | HIGH |
| G-019 | RBAC | DEV personas for denial matrix | Full headed denials | PARTIAL | `.env.audit` accounts | IAM | MEDIUM |
| G-020 | Registry | Correct CADM-07 registry row | No false “Built in DEV” | CONFLICTING | G-003 | MODULE_STATUS_REGISTRY | CRITICAL |
| G-021 | R31 | Document operational desks | Registrar manual complete | PARTIAL | CADM-07 missing; CADM-08 denied | nav-config | HIGH |

---

# 7. Self-audit of this supplement

| Check | Result |
| --- | --- |
| Parent handover preserved? | YES — not rewritten |
| JAVA tip inspected without merge? | YES — `git fetch` + `show`/`ls-tree` |
| CADM-05…08 covered? | YES with honest CADM-07 conflict |
| R31 covered? | YES |
| Screens design vs operational distinguished? | YES for CADM-05…08 |
| Detailed manuals only for available apps? | YES — CADM-07 excluded |
| Bootstrap SQL located? | YES — `database/migrations/Scripts_V3.0/` on JAVA |
| Migrations executed? | NO |
| Commits/pushes? | NO (per task) |
| Secrets printed? | NO |

---

# 8. Pointer back to parent document

For MVP attendance/timetable trial path, env safety rules, and LPR screen list, continue to use:

`docs/project-handover/CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md`

For college administration product truth after late-2026 CADM/IADM work, **require this supplement + `feature/java-backend-integration`**.
