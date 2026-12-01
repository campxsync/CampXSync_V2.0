# CADM-02 Step 0 Preflight Report (CADM-02-US-001)

**Story:** CADM-02-US-001 — Step 0 preflight report (read-only inventory)  
**Slice:** S0  
**Date:** 2026-12-01  
**Branch:** `feature/java-backend-integration` (inspected; not switched)  
**DB:** Development Supabase project CampXSync-Architecture-Dev (`azulbaxszsqxymqmlwfe`) only  
**Rule:** Read-only. No source-code modification, database modification, migration, permission change, Git commit of application code, or route change in the investigation itself. This report file is the US-001 deliverable.

---

## Sources consulted (paths verified present)

| Document | Path | Result |
|---|---|---|
| CADM-02 user stories CSV (42 rows) | `docs/user-stories/CampXSync_CADM-02_User_Stories.csv` | **FOUND** |
| CADM-02 Detailed Blueprint | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CampXSync_CADM-02_Detailed_Blueprint_V1.1.md` | **FOUND** (file name V1.1; document header text says “Blueprint version: V1.0” — recorded as naming discrepancy; content used as authoritative) |
| CADM-02 blueprint PNG | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-02_Detailed_Blueprint_V1.0_final.png` | **FOUND** (filename V1.0_final; companion visual for the V1.1 markdown) |
| CADM Architecture Design | `D:\CampXSync\Documentation\CollegeAdminModule\CADM_Architecture_Design.md` | **FOUND** |
| RBAC Matrix V3.0 | `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` | **FOUND** |
| Tenant-parameter sweep | `docs/iadm/TENANT_PARAMETER_SWEEP.md` | **FOUND** |
| CADM-01 Step 0 | `docs/cadm/cadm-01/STEP0_REPORT.md` | **FOUND** |
| CADM-01 Detailed Blueprint V1.2 | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CampXSync_CADM-01_Detailed_Blueprint_V1.2.md` | **FOUND** |
| Engineering standards | `docs/engineering/LOGGING_AND_ERROR_HANDLING_STANDARD.md` (ENG-STD-001), `docs/engineering/SERVICE_TEMPLATE.md` | **FOUND** |
| Design system root | `docs/design/stitch/` | **FOUND** (CADM-02 stitch pack **NOT FOUND** yet) |

---

## Plain-language glossary (first use)

| Term | Meaning |
|---|---|
| CADM-02 | College Administration Module, service 02: college user-account administration after first-admin handover |
| IADM-01 | Institute & Tenant Lifecycle — creates first College Admin and records CADM handover |
| IADM-03 | Identity & Access Governance — institute administrator profiles and ceilings |
| CADM-03 | College Roles & Access Admin — **not built** as a service yet |
| RLS | Row-level security (database rules limiting which rows a session can see or change) |
| HMAC | Hash-based message authentication used by the API Gateway to sign calls to Java services |
| Shared audit | Platform store `audit.events` written via `audit.log_event` |
| DEV | CampXSync-Architecture-Dev only; never staging or production |

---

## Conflict note — “14 gates” vs Blueprint Panel 16

- **Blueprint V1.1 Panel 16** lists **10** numbered STEP 0 gates (not 14).
- The CSV acceptance text says “gates 1 to 14”.
- **Resolution:** Answer the **10 Blueprint Panel 16 STEP 0 gates** verbatim below, then answer the CSV/prompt **expanded inventory items (1–14)** so every required finding is covered. Do not invent four extra blueprint gate numbers.

---

# Part A — Blueprint Panel 16 STEP 0 gates (1–10)

## Gate 1 — Inventory legacy `college-admin-service`

**Finding:** Legacy college user management exists inside `services/administration-services/college-admin-service` (ADM-02), port **8082**, gateway prefix **`/api/v1/college-admin`**.

### Routes (controller surface)

Controller: `CollegeAdminController.java` under `/api/v1/college-admin/**`. User/RBAC-related routes:

| Method | Path | Handler | Persistence today | Treatment proposal |
|---|---|---|---|---|
| POST | `/users` | `handleCreateCollegeUser` | **In-memory** `ConcurrentHashMap` in `CollegeAdminDomainService` | **rewrite** into CADM-02 (must not copy in-memory model) |
| GET | `/users` | `handleListCollegeUsers` | In-memory | **rewrite** |
| POST/GET | `/roles` | create/list college roles | In-memory | **retire-proposal** (CADM-03 ownership; keep live until owner approves) |
| DELETE | `/roles/{id}` | delete role | In-memory | **retire-proposal** (CADM-03) |
| POST/GET | `/permissions` | create/list college permissions | In-memory | **retire-proposal** (CADM-03) |
| POST/GET/DELETE | `/role-bindings` | bind/revoke | In-memory | **retire-proposal** (CADM-03) |
| POST/GET | `/access/reviews` | access reviews | In-memory | **retire-proposal** / keep until owner |

Other college-admin routes (profile, departments, programs, settings, documents, calendar, reports, workflows, …) remain **keep** for non–CADM-02 ownership (CADM-01 / academic / other). **No route retired in this story.**

### Controllers / Java services

- `CollegeAdminApplication` → `CollegeAdminServer` → `CollegeAdminController` → `CollegeAdminDomainService`.
- Models: `CollegeModels.CollegeUser`, `CollegeRole`, `CollegePermission`, `CollegeRoleBinding`, `CollegeAccessReview`.
- Security: `GatewayHmacVerifier`, `UserSecurityContext`, `CollegeResolver`.

### Persistence

- **College users / roles / bindings / permissions / access reviews:** **NOT FOUND** as PostgreSQL repositories — only in-memory maps (`collegeUsers`, etc.). Restart loses data.
- **Authoritative app profile store already on DEV:** `iam.user_profiles` (+ `core.persons`) — used by IADM-01/IADM-03 for institute/first-admin profiles. Columns include `id`, `tenant_id`, `person_id`, `college_id`, `department_id`, `username`, `email`, `full_name`, `status`, `row_version`, soft-delete. **RLS enabled; FORCE RLS = false** (DEV query).
- **No** `cadm02` schema / `college_users` table. **NOT FOUND.**

### Supabase Auth calls from college-admin-service

**NOT FOUND.** Legacy `/users` never calls Supabase Auth. Auth Admin usage exists elsewhere (IADM-01 / IADM-03 `SupabaseAuthAdminClient`).

### Permission keys

- Legacy Java path: **NOT FOUND** string checks for `cadm02.*` / college-user keys — gateway HMAC + role context only.
- DEV `iam.permissions`: `adm02.manage|review|view|view.all|view.own|write|write.own` present.
- `cadm02.*` keys: **NOT FOUND**.
- `cadm01.*` keys: present (prior CADM-01 additive migration); do not modify existing grants in CADM-02 work.

### RLS assumptions

- In-memory users: **no RLS** (not in PostgreSQL).
- `iam.user_profiles`: RLS **enabled**, FORCE **false**.
- TENANT_PARAMETER_SWEEP documents college-admin body `collegeId` risks on departments/programs (A1#5–#7).

### Audit behaviour (legacy users)

- In-memory `recordAudit` / `AuditEvent` with action `COLLEGE_USER_REGISTERED` via college-admin’s own audit helper — **not** proven as shared `audit.log_event` for the user path.
- Shared audit pattern (required for CADM-02): `audit.log_event` → `audit.events`; per-service `DurableAuditWriter` (IADM-08 / CADM-01 pattern).

### Tests

- `CollegeAdminServiceTest.testRegisterCollegeUser*` (create / missing userId 400 / duplicate 409).
- No headed CADM-02 demo pack: **NOT FOUND**.

---

## Gate 2 — Client-supplied college ID vulnerability

**Finding:** Confirmed for legacy college-admin department/program paths; **user endpoints do not currently take a college ID** (in-memory, no college scope field on create).

| Path | Client college ID? | Evidence | CADM-02 implication |
|---|---|---|---|
| `POST /departments` | **Yes** — `extract(body, "collegeId")` | `CollegeAdminController` ~704; TENANT_PARAMETER_SWEEP A1#5 | Correct when/if moved; CADM-02 must **never** trust body/query/header college |
| `POST /programs` | **Yes** — body `collegeId` | Controller ~776; A1#6 (program repo now derives from department under tenant — partial mitigation) | Out of CADM-02 scope; do not copy pattern |
| BFF departments POST | Session college injected into body | Sweep A1#7 | Amplifier of #5 |
| `POST/GET /users` | **No collegeId field** | Controller ~1058–1083 | Still unsafe for CADM-02: no identity-derived college scope at all |
| Profile/settings | Resolver from tenant claims (not body college) | CADM-01 Step 0 / `CollegeResolver` | Pattern to prefer for scope |

`CollegeResolver.resolveTrustedCollegeId` still accepts an optional **client** college UUID if it belongs to the claim tenant — that is **not** “identity-derived college membership” for a single-college actor. CADM-02 must resolve college from verified identity + authoritative records only (Blueprint Panel 9 rule 3).

---

## Gate 3 — IADM-01 handover completion signal

**Finding (reuse + re-verify CADM-01 Step 0):** Authoritative signal is table **`plat.college_cadm_handovers`**, column **`status = 'COMPLETED'`**, written by **IADM-01** (`TenantLifecycleService`).

**DEV read-back (2026-12-01):** 1 row — `status=COMPLETED`, `cadm01_interim=true`, `cadm02_interim=true`, ack timestamps present, `has_r04=true`, college `a787519c-…`, tenant `61e9b962-…`.

**Contract rules for CADM-02:**

1. Operational administration requires IADM-01 handover **`COMPLETED`**.
2. Do **not** infer completion from account existence, invitation sent, or a client flag.
3. `cadm01_interim` / `cadm02_interim` are **interim acknowledgement columns**, not a live CADM accept API (CADM-01 Step 0; TENANT_PARAMETER_SWEEP line 68).
4. Helpers such as `isHandoverCompleted` / IADM-03 `HandoverStatusService` read the same table.

---

## Gate 4 — Supabase Auth invitation / account contract and profile linkage

### Verified in-repo Auth Admin capability (IADM-01 / IADM-03 clients)

| Capability | Status | Evidence |
|---|---|---|
| Invitation | **SUPPORTED** (used) | `POST {SUPABASE}/auth/v1/invite` in `SupabaseAuthAdminClient.inviteUser` |
| Admin create user | **SUPPORTED** (fallback) | `POST …/auth/v1/admin/users` with `email_confirm:false` |
| Find by email | **SUPPORTED** (partial) | `GET …/auth/v1/admin/users?email=` + optional DB lookup |
| Email uniqueness behaviour | **SUPPORTED** (application-level) | Existing user → `LINKED_EXISTING`; HTTP 422 / “already” paths; **no tenant-neutral CADM-02 refusal message yet** |
| Idempotency | **PARTIAL** | Find-before-create; **NOT FOUND** formal Auth Admin idempotency key |
| Resend invitation | **NOT SUPPORTED** in verified adapters | **NOT FOUND** resend method in IADM-01/IADM-03 Auth clients |
| Deactivation / ban | **NOT SUPPORTED** in verified adapters | **NOT FOUND** `ban_duration` / ban update in Java Auth clients |
| Reactivation | **NOT SUPPORTED** in verified adapters | **NOT FOUND** |
| Blocking new sign-ins | **NOT SUPPORTED** in verified adapters | Depends on ban/update — not implemented |
| Session revocation | **NOT SUPPORTED** in verified adapters | **NOT FOUND** admin sign-out-all / revoke |
| Token refresh / max deactivation delay | **NOT SUPPORTED** / **NOT VERIFIED** | No measured contract in repo; UI must not claim “Immediate” |
| `generate_link` | Used in **demo scripts only** (OTP login), not as CADM invite resend | e.g. `scripts/demo/iadm03_s1_headed.mjs` |

**Credential storage:** Server env `CAMPX_SUPABASE_URL` + `CAMPX_SUPABASE_SERVICE_ROLE_KEY` (also referenced in `.env.audit` by name). Must never reach BFF/browser/logs.

**DEV invitation delivery:** IADM-01/IADM-03 responses set `notificationDeferred=true` / “notification delivery is delayed.” Live Supabase invite may still send mail depending on project Auth settings — **project Auth SMTP / disable-delivery setting: NOT FOUND documented in-repo as a forced off switch.** Capture/deferred messaging exists; treat real inbox delivery as a DEV risk until operator confirms Auth email disabled/captured.

**Account/profile linkage:** Auth user `id` aligns with `iam.user_profiles.id` in IADM first-admin / institute profile flows. CADM-02 should reuse this linkage pattern; must not create a parallel identity store.

---

## Gate 5 — CADM-03 role-assignment request contract

**Finding:** **NOT FOUND.**

- No `cadm-03-*` Java service folder.
- No gateway prefix `/api/v1/cadm/03`.
- Matrix row exists (RBAC §9); blueprint for CADM-03 “not written yet” (CSV US-040–042 HOLD notes).
- Legacy college-admin `/roles`, `/permissions`, `/role-bindings` are in-memory and **must not** become CADM-02’s role engine.

**Implication:** Release 2 stories **Held**. S06 must show exactly: **Role assignment is not available yet**.

---

## Gate 6 — Shared audit write/read contract

**Write:** `SELECT audit.log_event(...)` → `audit.events`. Per-service `DurableAuditWriter` (CADM-01 / IADM-08). Fail closed if audit cannot be confirmed. **NOT FOUND:** single shared Java audit jar (copy/reuse helpers).

**Read:** IADM-08 `GET /api/v1/iadm/08/audit/search` (+ detail/timeline) with institute/platform view keys; also direct safe SELECTs in some services.

**CADM-02 history (S08):** Must read shared audit — **no** CADM-02 history table. Event names must follow existing contract; do not invent. Proposed additive action codes later (e.g. `CADM02_*`) only when implementation stories register them.

**Blocked attempts:** Record where shared-audit contract supports them (follow IADM fail-closed / blocked patterns); do not invent a second store.

---

## Gate 7 — RLS / ABAC / permission-key mapping for CADM-02 actions

| Item | Status |
|---|---|
| `cadm02.*` permission keys | **NOT FOUND** — to be added additively in US-009 following `cadm01.*` pattern |
| Action→key mapping | **TBC** until US-009; do not authorize from role names or matrix letters alone |
| ABAC attributes for CADM-02 | **NOT FOUND** as a named CADM-02 policy pack |
| RLS on future CADM-02 objects | Required ENABLED + FORCED on new applicable objects (US-010) |
| `iam.user_profiles` FORCE RLS | **false** today |

Matrix letters **A** / **AS** must **not** be converted into permission keys (CSV US-009).

---

## Gate 8 — Which legacy routes move into separate CADM-02 Java service

| Candidate | Proposal | Notes |
|---|---|---|
| `/api/v1/college-admin/users` (GET/POST) | **Move semantics → rewrite** into CADM-02 | In-memory; cannot “move” durable logic that does not exist |
| `/roles`, `/permissions`, `/role-bindings`, `/access/reviews` | **Do not move into CADM-02** | CADM-03 ownership; keep live; retire only with owner approval |
| Profile/settings/etc. | **Keep** on college-admin / CADM-01 | Out of CADM-02 scope |

**Fixed rule:** Move code, do not copy. **No route retired** without owner approval (US-038 proposal only).

---

## Gate 9 — Exact actor scopes / field visibility for R05, R08, R31

| Actor | Matrix posture | Field/scope detail |
|---|---|---|
| R05 Principal | V/A as policy | View only for CADM-02 DEFAULT; **no** invented approval workflow. Exact fields **TBC** — use permitted display list below |
| R08 HOD | V limited | Department scope must come from Academic Modules (read-only). Exact mask list **TBC**. **No seeded HOD login persona in `.env.audit`** |
| R31 Registrar | V/AS where STM allows | View only unless a **confirmed STM workflow** exists. **NOT FOUND** STM workflow that grants CADM-02 assignment — treat AS as **not authorized** for CADM-02 Release 1 |

---

## Gate 10 — Reconfirm RBAC V3.0 CADM-02 row and M / A / AS definitions

### Verbatim — §4 Standard permission vocabulary (selected rows)

From `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` §4:

> **A** | Approve | Approve workflow  
> **AS** | Assign | Assign users / resources  
> **M** | Manage | Composite administer / configure within service (ownership tables)

### Verbatim — CADM-02 actor row (§9)

> | CADM-02 College User Administration | M | V/A as policy | V limited | V/AS where STM allows | — after handover | Post first-admin |

(Columns: Service | R04 | R05 Principal | R08 HOD | R31 Registrar | R03 | Notes)

**Interpretation rule (do not weaken):** Do **not** treat **A** or **AS** as permission to perform an operation unless a separate policy/permission key and STM workflow explicitly authorize it. R03 has **no** CADM-02 access after handover (`— after handover`). R28 is **not** listed on the CADM-02 row — no Auditor desk/history controls without a matrix change.

**R04 IADM ceiling:** CADM-03 / IADM-03 ceilings bound what R04 may eventually request; CADM-02 must not grant roles or escalate above ceilings. Exact ceiling key list for CADM-02 actions remains with IADM-03 / future CADM-03 contract.

---

# Part B — Expanded inventory (CSV / prompt items 1–14)

## 1. Existing college-admin-service routes

See Gate 1. Entrypoint port default **8082** (`CollegeAdminApplication`). Gateway: `GatewayConfig` maps `/api/v1/college-admin` → `http://localhost:8082/api/v1/college-admin`.

## 2. Controllers and Java services

See Gate 1. Separate CADM-02 service: **NOT FOUND** (only CADM-01 at `:8107` `/api/v1/cadm/01`).

## 3. College-user persistence and profile structures

| Structure | Status |
|---|---|
| Legacy `CollegeUser` in-memory | Present; fields: `id`, `userId`, `employeeRef`, `departmentId`, `displayName`, `status` (ACTIVE/SUSPENDED/DEACTIVATED), timestamps |
| `iam.user_profiles` | Present; candidate reuse for college-scoped application profile |
| `core.persons` | Present; person master used with profiles |
| Dedicated CADM-02 profile table | **NOT FOUND** |

## 4. Supabase Auth calls

See Gate 4. college-admin: **NOT FOUND**. IADM-01/IADM-03: invite/create/find.

## 5. Permission keys and grants

See Gates 1 and 7. Additive `cadm02.*` proposed in US-009; before/after hash of **existing** keys/grants must remain identical.

## 6. RLS assumptions and policies

See Gates 1 and 7. In-memory users bypass RLS entirely today.

## 7. Existing audit behaviour

See Gate 6. Legacy user registration uses local audit helper; CADM-02 must use shared `audit.log_event`.

## 8. Tests and existing frontend pages

| Item | Status |
|---|---|
| Unit tests for `/users` | Present in `CollegeAdminServiceTest` |
| Frontend CADM-02 desk (`/college/users` etc.) | **NOT FOUND** |
| `/college/account-provisioning` | **FOUND** but is **STM-07 student portal provisioning**, not CADM-02 staff/faculty admin |
| `/college/profile` | CADM-01 pattern to sibling |
| Stitch `docs/design/stitch/cadm-02/` | **NOT FOUND** |

## 9. Every code path accepting college ID from client-controlled body/query/headers

Primary list for college-admin (CADM-02 relevance):

1. `handleCreateDepartment` — body `collegeId`
2. `handleUpdateDepartment` / list responses echo collegeId
3. `handleCreateProgram` — body `collegeId`
4. Program/department list filters may accept college query/context parameters via domain service
5. `CollegeResolver.resolveTrustedCollegeId(..., clientCollegeId)` — optional client UUID
6. BFF `api/college/departments` historically injecting session college into body (sweep A1#7)

**Users path:** does not accept collegeId today (still must be fixed for identity-derived scope when rewritten).

Broader IADM client-tenant findings: see `docs/iadm/TENANT_PARAMETER_SWEEP.md` (out of CADM-02 ownership except as pattern warnings).

## 10. Existing permitted display fields

**Legacy API list/create display fields (evidence):** `id`, `userId`, `displayName`, `status` (list/create response). Create also accepts `employeeRef`, `departmentId` (not always returned in list JSON).

**`iam.user_profiles` display-capable columns (schema evidence):** `email`, `full_name`, `username`, `status`, `college_id`, `department_id`, `last_seen_at`, `row_version` (plus ids).

**DEFAULT for CADM-02 Release 1 editable/display set (Step 0 — not owner-approved expansion):**  
full name, email, account category (staff|faculty), status as returned by authoritative Auth/profile contract, college context from server, department if authorized.  
**Never:** password, tokens, invitation secrets.  
Exact final editable list remains constrained by OWNER-OPEN account-type decision and US-022.

## 11. Supabase Auth capabilities

See Gate 4 table (invitation through token-refresh delay). Unsupported Release 1 actions → mark affected stories **Partial** or **Not applicable** (e.g. US-025 resend → **Not applicable** unless a later verified contract appears). Do not invent workarounds.

## 12. Shared audit write/read contract

See Gate 6.

## 13. Shared Notification Service implementation status

**Finding:** One shared technical Notification Service is an architectural rule; a dedicated Notification microservice folder/API for CADM to call is **NOT FOUND**.

Current pattern: callers set **`notificationDeferred`** / delayed-delivery messages (IADM-01/IADM-03). IADM-03 exposes a notifications **contract** endpoint for audit vs best-effort messaging. CADM-02 must **not** build a parallel notification implementation.

## 14. Existing test personas

| Persona | Present? | Evidence (emails / vars only; no passwords printed) |
|---|---|---|
| R04 College Admin | **Yes** | `.env.audit` `COLLEGE_ADMIN_EMAIL` = `campxsync@gmail.com`; DEV role `COLLEGE_ADMIN` |
| R05 Principal | **Partial** | `.env.audit` `PRINCIPAL_EMAIL` = `principal.campx@gmail.com`. DEV profile at fixed id `c05a0000-…0005` currently shows email `principal.demo@campxsync.test` (mismatch vs `.env.audit` — report only; do not invent accounts) |
| R08 HOD | **Missing as seeded login** | Role code `HOD` exists in `iam.roles`; **no** HOD user returned in DEV assignment probe; **no** `HOD_EMAIL` in `.env.audit` |
| R31 Registrar | **Yes** | `REGISTRAR_PILOT_EMAIL` = `registrar.pilot.campx@gmail.com` |
| R03 Institution Admin | **Yes** | `INSTITUTION_ADMIN_EMAIL` = `inistituteadmin.campx@gmail.com` (+ other demo R03 seeds) |
| R28 Auditor | **Exists in DEV** | e.g. `auditor.iadm02.dev@campx.local` with role `AUDITOR` — **not** a CADM-02 desk actor per matrix |
| Unrelated (Faculty) | **Yes** | `FACULTY_EMAIL` = `faculty.campx@gmail.com` (not a CADM-02 manager) |

**Do not create missing personas in Step 0.**

---

# Part C — Additional Step 0 findings required by CSV

## CADM-03 existence and role-assignment path

**NOT FOUND** as implemented service/contract. Held for US-040–042.

## IADM-03 apply-versus-record-only decision (D-03)

**OWNER-OPEN.** V2 IADM-03 is record-only (`RECORDED`, “recorded, not applied”); legacy V1.4 apply routes restored and isolated. Evidence: `docs/iadm/iadm-03/IADM-03_FINAL_REPORT.md`, `CURSOR_START_HERE.md`. CADM-02 DEFAULT: a profile record alone does **not** imply active application access.

## Proposed Java service placement (for US-007)

| Item | Proposal | Clash check |
|---|---|---|
| Folder | `services/administration-services/cadm-02-user-management-service` | **NOT FOUND** today; follows CADM-01 naming |
| Port | **8108** | CADM-01 uses **8107**; IADM-01…08 use 8099–8106; college-admin **8082**; stop_stack currently lists through 8107 — 8108 free at preflight |
| Gateway prefix | `/api/v1/cadm/02` | Follows `/api/v1/cadm/01` |
| Health | `GET /api/v1/cadm/02/health` (+ `/health` style as CADM-01) | |
| Permission key prefix (proposal only until US-009) | Additive `cadm02.*` (e.g. `cadm02.users.view`, `cadm02.users.manage`, `cadm02.history.view`) — names finalized in US-009 |

## Existing frontend patterns to reuse

- CADM-01: `/college/profile`, `college-desk-chrome`, BFF under `frontend/src/app/api/college/profile`
- IADM desks under `/platform/...` with shared shell / design tokens in `docs/design/stitch/`
- Proposed CADM-02 routes (names to confirm in US-006): e.g. `/college/users`, `/college/users/[id]`, `/college/users/invite`, `/college/users/history` — **report at shell story; not created in Step 0**

## R04 IADM ceiling (relevant note)

Ceilings owned by IADM-03 (`iam.role_ceilings` / related). CADM-02 must refuse actions on institute-level administrators and accounts at/above R04 ceiling (US-026). Exact machine-readable ceiling API for CADM-02 consumption: verify again at implementation; do not invent.

---

# Part D — OWNER-OPEN / TBC carry-forward (from Blueprint Panel 16)

- Managed account types (DEFAULT: staff + faculty).
- Initial role assignment via CADM-03 (DEFAULT; Held until contract).
- IADM delegation vs ceilings only (DEFAULT: ceilings).
- Offboarding/archive/delete/retention (DEFAULT: only verified actions — deactivate/reactivate only if Auth contract verified; today Auth deactivate **NOT SUPPORTED** in adapters → US-023/024 likely **Partial** until adapter capability is verified against live Auth Admin API without inventing).
- History visibility DEFAULT: R04 only.
- R05 policy-defined A actions: none confirmed.
- R31 STM assignment: none confirmed for CADM-02.

---

# Part E — Panel 16 STEP 0 checklist summary

| Gate | Result |
|---|---|
| 1 Legacy inventory | **FOUND** — in-memory users/roles; port 8082 |
| 2 Client college ID | **FOUND** on departments/programs; users path lacks college scope entirely |
| 3 IADM-01 handover signal | **FOUND** — `plat.college_cadm_handovers.status=COMPLETED` |
| 4 Supabase Auth + linkage | **PARTIAL** — invite/create/find supported; resend/deactivate/reactivate/session revoke **NOT SUPPORTED** in verified adapters |
| 5 CADM-03 contract | **NOT FOUND** |
| 6 Shared audit | **FOUND** — `audit.log_event` / IADM-08 read |
| 7 RLS/ABAC/`cadm02.*` mapping | **NOT FOUND** for CADM-02 keys; profiles RLS on, FORCE off |
| 8 Move candidates | Users rewrite; roles→CADM-03 keep; no retire |
| 9 R05/R08/R31 field scopes | **TBC**; R08 persona missing |
| 10 RBAC M/A/AS + CADM-02 row | **Quoted verbatim** |

---

# Part F — US-001 acceptance mapping

| Criterion | Met? |
|---|---|
| Report at `docs/cadm/cadm-02/STEP0_REPORT.md` | Yes |
| Every Blueprint Panel 16 STEP 0 gate with evidence or NOT FOUND | Yes (10 gates; CSV “14” discrepancy documented) |
| Legacy inventory with move/rewrite/retire-proposal | Yes |
| Client college ID paths listed | Yes |
| IADM-01 handover from CADM-01 Step 0 confirmed | Yes |
| RBAC M, A, AS + CADM-02 row verbatim | Yes |
| Supabase Auth capabilities table | Yes |
| Shared audit + Notification Service status | Yes |
| Permitted display-field list | Yes (legacy + profile schema; DEFAULT noted) |
| Auth admin credential holding + DEV invite mail | Yes (env names only; delivery risk noted) |
| Personas present/missing | Yes |
| CADM-03 / D-03 status | Yes |
| Proposed folder/port/prefix | Yes |
| No application code / DB / route change | Yes |

---

## Next action

Proceed to **CADM-02-US-002** (Stitch design-system inventory) without waiting for approval, per owner execution instruction.  
Auth gaps that block specific Release 1 stories will be marked Partial/Not applicable when those stories are reached — they do **not** block unaffected stories.
