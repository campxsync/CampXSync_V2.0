# CADM-03 Step 0 Evidence Pack (CADM-03-US-001)

**Story:** CADM-03-US-001 — Read-only evidence pack (Step 0)  
**Slice:** S0  
**Date:** 2026-12-02  
**Branch:** `feature/java-backend-integration`  
**DB:** Development Supabase CampXSync-Architecture-Dev (`azulbaxszsqxymqmlwfe`) only  
**Rule:** Read-only discovery. No production. This report is the US-001 deliverable.

---

## Sources consulted (paths verified present)

| Document | Path | Result |
|---|---|---|
| CADM-03 Detailed Blueprint V1.2 (Markdown) | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-03_Detailed_Blueprint_V1.2.md` | **FOUND** |
| CADM-03 blueprint PNG | `D:\CampXSync\Documentation\CollegeAdminModule\MicroServies\CADM-03_Detailed_Blueprint_V1.2_16-Panel.png` | **FOUND** |
| CADM-03 user stories CSV (42 rows) | `docs/user-stories/CampXSync_CADM-03_User_Stories.csv` | **FOUND** |
| Agreement | `docs/AGREEMENT.md` | **NOT FOUND** — governing file is `docs/AGREEMENT_V2.1.md` (**FOUND**; used) |
| RBAC Matrix V3.0 §§21.1 / 21.4 | `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` | **FOUND** |
| CADM-01 / CADM-02 evidence conventions | `docs/cadm/cadm-01/`, `docs/cadm/cadm-02/STEP0_REPORT.md` | **FOUND** |

---

## Plain-language glossary

| Term / code | Meaning |
|---|---|
| CADM-03 | College Roles & Access Administration — college-scoped role assignment inside IADM-03 ceilings |
| IADM-03 | Platform Identity & Access Governance (service on port **8101**) |
| IADM-08 | Audit / health / operations search (port **8106**) |
| R04 | College Admin |
| R05 | Principal (approval-limited in CADM-03; no §21.1 grantor row) |
| R08 | Head of Department (HOD) — **no** CADM-03 access |
| R31 | Registrar — assignment only under a recorded delegation |
| R03 | Institution Admin — ceiling governance via IADM-03, not CADM-03 operator |
| R28 | Auditor — IADM-08 read-only; no CADM-03 assignment screens |
| RLS | Row-level security (database rules limiting which rows a session can see or change) |
| FORCE RLS | Table rule that even table owners must pass RLS policies |
| Ceiling | Grantor limit: which roles a grantor may assign (from RBAC §21.1 / `GrantorCeiling`) |
| Shared IAM | Platform identity tables (`iam.role_assignments`, `iam.has_permission`, …) |
| V1.4 legacy routes | Older IADM-03 assign/revoke/catalogue apply HTTP routes still on :8101 |
| DEV | CampXSync-Architecture-Dev only; never staging or production |

---

# 1. IADM-03 ceiling listing — College Admin (R04) and Registrar (R31)

## 1.1 Where ceilings live

| Source | Path / object | Status |
|---|---|---|
| Java ceiling (runtime) | `services/administration-services/iadm-03-identity-access-service/.../GrantorCeiling.java` | **VERIFIED** |
| Design authority | RBAC Matrix V3.0 §21.1 | **VERIFIED** |
| Governance snapshot | `GovernanceReadService.ceilingMatrix()` → `"source": "RBAC v3.0 §21.1 encoded in GrantorCeiling"`, `"r04Mode": "REQUEST_ONLY"` | **VERIFIED** |
| DB ceiling table / seed | — | **NOT FOUND** |
| Per-role `approval_required` flag in IADM-03 | — | **NOT FOUND** (CADM-03 D02 will need owner/input or a later IADM-03 field) |

## 1.2 R04 College Admin

| Attribute | Finding | Status |
|---|---|---|
| IADM-03 direct assign | Always denied — “request-only in IADM-03; direct grants are unavailable” | **VERIFIED** |
| Hard prohibits (`R04_PROHIBITED`) | R01–R07, R27, R28, R37, R38 (+ name aliases) | **VERIFIED** (code + matrix) |
| Matrix may-assign text | “Operator roles inside own college and inside the CADM ceiling” | **VERIFIED** (matrix) |
| Positive closed list of assignable roles | Not enumerated in `GrantorCeiling` | **TBC** → owner B3 allowlist |
| Scope | Own college | **VERIFIED** |
| Approval-required classes | Not encoded in IADM-03 ceiling data | **NOT FOUND / TBC** |

## 1.3 R31 Registrar

| Attribute | Finding | Status |
|---|---|---|
| Grantor branch in `GrantorCeiling` | **None** — falls through to “Grantor authority is unknown or ambiguous — fail closed.” | **VERIFIED** |
| §21.1 grantor row | **None** | **VERIFIED** |
| IADM-03 permission keys | R31 receives none of the `iadm03.*` V2 keys | **VERIFIED** (docs + templates) |
| CADM-03 expectation | Assign only under a **valid recorded delegation** (OWNER DECISION B1) | Blueprint fact; implementation **HOLD** until B1 |

## 1.4 RECOMMENDATION — first-release role list (owner decision B3)

**Label: RECOMMENDATION only — not a decision. Product default allowlist stays empty until the owner sets B3.**

Suggested release-one college-scoped operators (intersection with hard excludes R01–R07 / R27 / R28 / R37 / R38; STM-owned R25/R26/R32 excluded):

| Code | Role name | Why |
|---|---|---|
| R08 | HOD | Department ops |
| R09 | Program Coordinator | Program ops |
| R10 | Faculty | Teaching |
| R11 | Section Coordinator | Section ops |
| R33 | Admissions Officer | College admissions |
| R34 | Department Staff | Department staff |
| R35 | Academic Records Officer | College records |
| R36 | Document Verifier | Document ops |
| R39 | Faculty Advisor | Advisee scope |

**Out of recommendation for release one (owner may expand later):** R12–R24 domain owners, R29–R31, specialty ops, anything in `R04_PROHIBITED`.

**Approval-required:** no IADM-03 flags today → treat as owner B3 / D02 input (**TBC**).

---

# 2. Assignment write path — does IADM-03 apply or only record?

| Claim | Evidence | Status |
|---|---|---|
| IADM-03 V2.0 is **record-only** | `RecordOnlyGrantWorkflowService`: approve → `status=RECORDED`, `statement="recorded, not applied"`, `recordedOnly=true`; does not modify `iam.role_assignments` / permission tables | **VERIFIED** |
| Writes to `iadm03` schema only (V2) | `iadm03.grant_requests`, `iadm03.grant_decisions`, … | **VERIFIED** |
| IADM-03 D-03 (apply vs record-only) | Still **OWNER-OPEN**; V1.4 apply coexists | **VERIFIED** (`IADM-03_FINAL_REPORT.md`, `LegacyV14Routes`) |
| CADM-03 independence | Reads ceilings; must **not** call V1.4 apply routes; writes via one shared-IAM assignment function (DEFAULT D06) | Blueprint DEFAULT; implementation after Checkpoint 1 |

### Legacy V1.4 routes still on port 8101 (`/api/v1/iadm/03`)

| Method + path | Behaviour | Status |
|---|---|---|
| `POST …/grants/assign` | Writes `iam.role_assignments` (applies) | **VERIFIED** |
| `POST …/grants/revoke` | Soft-deletes assignment | **VERIFIED** |
| `POST …/grants/appoint-r03` | Appoints Institution Admin | **VERIFIED** |
| `POST …/grants/r03-change/{id}/decide` | Grant-change decide/apply | **VERIFIED** |
| `GET/POST …/catalog-changes` (+ decide) | Catalogue propose / apply | **VERIFIED** |
| Literal path `/grants/apply` | **NOT FOUND** — apply behaviour is via assign/revoke/catalogue decide | **VERIFIED absent** |

Inventory class: `LegacyV14Routes.java` + `Iadm03Controller.java`.

---

# 3. Token-claim path (owner decision 2026-11-23)

| Step | Mechanism | Status |
|---|---|---|
| Login JWT | Supabase Auth; gateway requires `app_metadata.tenant_id` | **VERIFIED** |
| Role for downstream | Gateway **re-resolves** from DB (`JdbcIdentityResolver`: platform admins + `iam.user_profiles` + `iam.role_assignments`) → trusted headers | **VERIFIED** |
| Runtime authorization | Services call `iam.has_permission(...)` under RLS session context | **VERIFIED** |
| IADM-03 on per-request path? | **No** — `iadm03OnRequestPath=false`; `docs/iadm/iadm-03/S0_DECISION_PACK.md` binding decision 2026-11-23 | **VERIFIED** |
| Refresh / cache | Gateway identity cache TTL **5 minutes** (`CACHE_TTL_MS`); no refresh interval specified in product UI copy | **VERIFIED** |
| Cache invalidate from IADM-03 grant paths | `invalidate` exists; **not wired** from V2 record-only grant paths | **VERIFIED (gap)** |
| Validity windows | Gateway filters `valid_from` / `valid_to` when resolving assignments | **VERIFIED** |

UI wording required by blueprint: **“Assigned — takes effect at next sign-in/refresh”**.

---

# 4. Existing role-assignment code — college-admin-service (:8082) and shared IAM

## 4.1 college-admin-service (port 8082)

| Item | Finding | Status |
|---|---|---|
| Gateway prefix | `/api/v1/college-admin` | **VERIFIED** |
| Role / binding routes | `POST/GET /roles`, `/permissions`, `POST/GET/DELETE /role-bindings` | **VERIFIED** |
| Persistence | **In-memory** `ConcurrentHashMap` — not `iam.role_assignments` | **VERIFIED** |
| Ceiling / shared IAM checks | Local SoD only; no `GrantorCeiling` | **VERIFIED** |
| Trusted caller | `LogContext.getUserId()` with weak fallback | **VERIFIED** (insufficient for CADM-03) |

**Do not reuse for effective grants.**

## 4.2 Shared IAM assignment surfaces

| Surface | Suitability for CADM-03 | Status |
|---|---|---|
| `plat.assign_institution_admin` | R03 only | **VERIFIED** — reject for general CADM-03 |
| `plat.assign_college_admin` | R04 first-admin only; caller platform/R03 | **VERIFIED** — reject for general operators |
| V1.4 `GrantGovernanceService.assignGrant` | Applies to `iam.role_assignments` with ceiling + validity; **legacy public route** CADM-03 must not call | **VERIFIED** |
| V2 `RecordOnlyGrantWorkflowService` | Records only; no apply | **VERIFIED** |
| Generic CADM-callable shared-IAM assign function | **NOT FOUND** | **VERIFIED absent** |

## 4.3 RECOMMENDATION — reuse or new? (OWNER-OPEN at Checkpoint 1)

| Option | Verdict |
|---|---|
| Reuse college-admin in-memory bindings | **Reject** |
| Call legacy V1.4 `/grants/assign` from CADM-03 | **Reject** (blueprint D06 / US-006 / US-027) |
| Reuse `plat.assign_college_admin` for all operator roles | **Reject** (R04-only specialist) |
| **Add a new shared-IAM assignment function** (trusted request context only; ceiling + scope + tenant inside; callable only by CADM-03; optional validity; confirm-before-Active) | **RECOMMEND** |

Closest code to adapt as patterns (not to call as-is): `GrantGovernanceService.assignGrant` / revoke.  
**This is a recommendation for the owner — not decided by Cursor.**

---

# 5. Schema, RLS, audit write, IADM-08 search

| Concern | Finding | Status |
|---|---|---|
| IADM-03 own schema | `iadm03` — six tables; `tenant_id`; **FORCE RLS** on every table | **VERIFIED** (`20261127010000_iadm03_v2_keys_and_schema.sql`) |
| CADM-03 schema today | **Absent** — no `cadm03` schema / service | **VERIFIED absent** |
| Per-service audit write | `audit.log_event` → `audit.events` via `DurableAuditWriter`; fail-closed (`CADM01_` / `CADM02_` / `IADM03_` prefixes) | **VERIFIED** |
| IADM-08 search | `GET /api/v1/iadm/08/audit/search?action=…` (`action ILIKE`); supports prefix filter | **VERIFIED** |
| CADM03_ events in IADM-08 | No events yet | **TBC** until US-008 live proof |
| Proposed CADM-03 mirror | Port **8109**, prefix `/api/v1/cadm/03`, schema `cadm03`, keys `cadm03.*`, audit prefix `CADM03_` | **PROPOSED** (CADM-01=8107, CADM-02=8108; 8109 free in repo) |

### Proposed additive permission keys (US-003 — exact list for S0)

| Key | R04 | R05 | R31 | R08 |
|---|---|---|---|---|
| `cadm03.access.view` | yes | yes | yes (delegated scope later) | **no** |
| `cadm03.request.submit` | yes | no | yes (after B1) | **no** |
| `cadm03.request.approve` | no | yes | no | **no** |
| `cadm03.assign.apply` | yes | no | yes (after B1) | **no** |
| `cadm03.assign.revoke` | yes | no | yes (after B1) | **no** |
| `cadm03.delegate.manage` | yes (after B1) | no | no | **no** |

Existing non-`cadm03.*` keys/grants must stay unchanged (hash proof at apply).

---

# 6. DEV personas

| Role | `.env.audit` email var | Password var | Status |
|---|---|---|---|
| R04 College Admin | `COLLEGE_ADMIN_EMAIL` | `COLLEGE_ADMIN_PW` | **VERIFIED** (vars present) |
| R05 Principal | `PRINCIPAL_EMAIL` | `PRINCIPAL_PW` | **VERIFIED** (vars); email-alignment with DEV profiles **TBC** without live probe |
| R31 Registrar | `REGISTRAR_PILOT_EMAIL` | `REGISTRAR_PILOT_PW` | **VERIFIED** |
| R08 HOD | `HOD_EMAIL` | `HOD_PW` | **VERIFIED** (vars present; CADM-02 Final Seven still notes Academic Modules seed gaps) |
| R03 Institution Admin | `INSTITUTION_ADMIN_EMAIL` | `INSTITUTION_ADMIN_PW` | **VERIFIED** |

Passwords never printed or committed. Live CADM-03 claims matrix → US-010.

---

# 7. DEV-REPORTED statements — verification grid

| # | Blueprint DEV-REPORTED claim | Mark |
|---|---|---|
| A | IADM-03 V2.0 is record-only; “recorded, not applied”; writes to `iadm03` | **VERIFIED** |
| B | Older V1.4 assign/revoke/apply routes coexist on :8101 | **VERIFIED** (assign/revoke + related; literal `/grants/apply` absent) |
| C | IADM-03 D-03 still OWNER-OPEN | **VERIFIED** |
| D | IADM-03 own schema + FORCE RLS pattern | **VERIFIED** |
| E | Per-service audit write → IADM-08 search | **VERIFIED** (contract); live CADM03_ proof **TBC** |
| F | DEV personas R04, R05, R31, R08, R03 usable | **PARTIAL** — env vars **VERIFIED**; live CADM-03 claims **TBC** (US-010) |
| G | college-admin-service :8082 assignment-related code exists | **VERIFIED** (in-memory; not suitable for reuse) |
| H | Token-claim / IADM-03 not on per-request path (2026-11-23) | **VERIFIED** |

---

# 8. Real blockers?

| Question | Answer |
|---|---|
| New infrastructure / Kafka / MongoDB needed? | **No** |
| Missing blueprint or CSV? | **No** (both found; `docs/AGREEMENT.md` missing but V2.1 present) |
| Step 0 blocker that stops S0? | **No** — proceed with S0/S1 under owner authorization |
| Must stop before writing assignments? | **Yes at Checkpoint 1** — owner confirms B3 allowlist + reuse-or-new function; B1 keeps US-034–038 HOLD |

---

# 9. Checkpoint 1 inputs (preview)

1. **B3** — adopt / amend / replace the recommended first-release role list (section 1.4). Until set, allowlist remains empty (nothing assignable).
2. **Reuse-or-new** — recommend **NEW** shared-IAM assignment function (section 4.3).
3. **B1** — Registrar delegation issuer (HOLD; not required for S0/S1).
4. **Stitch** — eight screen designs under `docs/design/stitch/cadm-03` (US-009) for owner review before screen build completes.

---

**End of Step 0 — continuing to S0 under owner authorization (DEV only).**
