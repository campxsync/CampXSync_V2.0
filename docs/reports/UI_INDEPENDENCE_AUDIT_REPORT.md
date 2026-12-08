# UI Independence Readiness Audit — CampXSync ACD Desks

**Mode:** READ-ONLY, one pass  
**Scope:** ACD (Academic) college desks (courses, subjects, curricula, assessments, academic-calendar, learning-resources, academic-analytics, batches, timetable, attendance) and R05 Principal / R07 Dean / R08 HOD / R09 Program Coordinator / R10 Faculty variants  
**Audit date:** 2026-12-06  
**Nothing in this report is approved work.**

---

## G1 — Start state (recorded first)

| Field | Value |
| --- | --- |
| Branch | `feature/java-backend-integration` |
| Full commit hash | `56a3ae8a51c4c2285c53d1cf39622c260cd846b9` |
| Staged files | *(none)* |

### Modified (unstaged)

- `docs/cadm/cadm-02/CADM-02_COMPLETION_GAP_ANALYSIS.md`
- `docs/cadm/cadm-02/evidence/US035_PERSONA_SECURITY.md`
- `docs/cadm/cadm-02/evidence/US036_SYNTHETIC_DATA.md`
- `docs/cadm/cadm-02/evidence/US037_HEADED_CHECKLIST.md`
- `docs/cadm/cadm-06/BUILD_REPORT.md`
- `logger/classpath.txt`
- `services/administration-services/iadm-01-tenant-lifecycle-service/src/main/java/com/campx/iadm/lifecycle/controller/Iadm01Controller.java`
- `services/administration-services/iadm-02-platform-config-service/classpath.txt`

### Untracked (paths only; pre-existing working tree — not created by this audit)

- `.cursor/settings.json`
- `classpath.txt`
- `docs/cadm/cadm-01/evidence/` (screenshots + webm)
- `docs/cadm/cadm-02/` closure/wave reports, evidence dirs, wave_c markdown
- `docs/cadm/cadm-06/evidence/headed/`
- `docs/design/evidence/` and `docs/design/stitch/` (many design assets)
- `docs/iadm/iadm-03/evidence/`, `docs/iadm/iadm-07/_fe.err`
- `docs/reports/` verify dumps, compare files, playwright videos, `ACD_POST_STEP0_IMPLEMENTATION_TRAIL_REPORT.md`
- `docs/user-stories/CADM-06_User_Stories.csv`
- `scripts/demo/cadm02_*.mjs`, `scripts/demo/merge_redesign_walkthrough_headed.mjs`
- `scripts/dev/_acd_*.mjs`, `scripts/dev/acd_persistence_honesty_pass.mjs`, `scripts/dev/start_wave_a_desk.ps1`
- Multiple `services/**/classpath.txt` under administration-services and student-services

**Preservation:** No stash, reset, checkout, clean, commit, pull, or branch switch was performed. The only file created by this audit is this report.

---

# CHECK A — Frontend audit (ACD desks)

## A findings

### A1 — Business rules and permission decisions inside the frontend

#### Pattern summary (PRESENTATION ONLY — not exhaustively listed)

**Verdict for pattern: VERIFIED**

ACD client managers commonly treat HTTP 403 from BFF/gateway as UI denial banners, and hide write controls when a boolean prop is false.

Examples:

1. `frontend/src/app/(dashboard)/college/courses/courses-manager.tsx` ~51–54, 84–87 — `res.status === 403` → `setDenied(true)` (PRESENTATION ONLY).
2. `frontend/src/app/(dashboard)/college/timetable/timetable-grid.tsx` ~214 — `{canWriteSlots && (...)}` hides slot create UI (PRESENTATION ONLY).
3. `frontend/src/app/(dashboard)/college/attendance/attendance-manager.tsx` ~633–649 — correction UI gated by `canWriteCorrections`; HOD (R08 Head of Department) shown “View only” (PRESENTATION ONLY).

#### CLIENT-SIDE ENFORCEMENT / CLIENT-SIDE BUSINESS DECISION (with Java cross-check)

**A1-F1 — CONFIRMED — CLIENT-SIDE ENFORCEMENT (BFF + page gates via local role matrix)**  
**Check verdict: VERIFIED**

Shared policy functions in `frontend/src/lib/auth/role-policy.ts` independently decide which UI roles may access or mutate ACD desks:

| Function | Lines | Roles allowed (plain labels) |
| --- | ---: | --- |
| `canAccessAcdAcademicDesk` | 81–90 | college_admin (R04 College Admin), principal (R05), dean (R07), hod (R08), coordinator (R09 Program Coordinator), platform_admin |
| `canWriteTimetableSlots` | 93–102 | same set as desk access |
| `canWriteBatchMaster` | 105–114 | same |
| `canWriteAttendanceCapture` | 122–131 | college_admin, principal, dean, coordinator, faculty (R10), platform_admin — **excludes hod (R08)** |
| `canViewAttendanceDesk` | 134–144 | includes hod |

**Code paths (desk → enforcement):**

1. **Batches page:** `college/batches/page.tsx` L20 → `canAccessAcdAcademicDesk`; L36 → `canWriteBatchMaster` → create form visibility; POST BFF `api/college/batches/route.ts` L31–40 → `canWriteBatchMaster` returns **403 Forbidden** before gateway call.  
2. **Attendance page:** `college/attendance/page.tsx` L16 → desk access; L86 → `canWriteAttendanceCapture` prop; BFF `api/college/attendance/sessions/route.ts` L30 / L109, `corrections/route.ts` L32, `records/route.ts` L35 / L145 — local role checks return 403.  
3. **Timetable entries BFF:** `api/college/timetable/entries/route.ts` L97 → `canWriteTimetableSlots` → 403.  
4. **Middleware route allowlists** (duplicate of policy): `frontend/src/middleware.ts` L211–257 — R05/R07/R08/R09 college path prefixes for batches/timetable/attendance/students.

**Java independent enforcement (same rules, different mechanism):**

- Batch write: `services/academic-services/batch-management-service/.../UserSecurityContext.java` L134–143 — `iam.has_permission` for `acd07.write` / `acd07.manage` / `acd07.write.own` (ACD-07 batch permission family).  
- Attendance write: `services/attendance-services/attendance-service/.../UserSecurityContext.java` L120–130 — `acd08.write` / `acd08.manage` / `acd08.write.own` (ACD-08 attendance permission family).  
- Courses: `course-management-service/.../UserSecurityContext.java` + `CourseController` `requireAcd03PermissionInPostgres` — `acd03.*` via `iam.has_permission`.

**Classification note:** Local role lists are **CLIENT-SIDE ENFORCEMENT** at Next.js BFF/page layers (they authoritatively stop the browser/BFF path). They are **not** the sole authority when `fetchFromGateway` / gateway → Java runs with Channel A JWT (signed login token) and PostgreSQL `iam.has_permission`. Where both exist, risk is dual-policy drift, not exclusive client authority over the domain DB.

---

**A1-F2 — CONFIRMED — CLIENT-SIDE ENFORCEMENT (Wave A–C desks hard-coded to college_admin only)**  
**Check verdict: VERIFIED**

Desks for courses, subjects, curricula, assessments, academic-calendar, learning-resources, academic-analytics gate with `resolution.session.role !== 'college_admin'` (example: `college/courses/page.tsx` L15–16; matching BFF `api/college/courses/route.ts` L41–42). Principal/Dean/HOD/Coordinator **cannot** open these desks via UI even if Java grants exist.

Java still enforces `acd03.*` (and peer families) on gateway-routed calls — **VERIFIED** for courses; other Wave desks follow the same BFF pattern (college_admin only) — Java peer enforcement cited for courses; full per-desk grant matrix crosswalk for calendar/resources/analytics left as carry-over.

---

**A1-F3 — POTENTIAL CONCERN — CLIENT-SIDE ENFORCEMENT inconsistency (timetable root POST vs entries POST)**  
**Check verdict: VERIFIED (inconsistency); Java path UNVERIFIED for root POST role set**

- `api/college/timetable/route.ts` L80–92 — POST allows only `college_admin` \| `platform_admin`.  
- `api/college/timetable/entries/route.ts` L97 — POST uses `canWriteTimetableSlots` (includes R05/R07/R08/R09).  

So R05 Principal can be allowed to write entries but denied creating/publishing timetable roots at BFF. Java timetable `acd09.*` enforcement exists in timetable-management-service (permission-family tests present); exact parity with this BFF split was not fully line-traced in one pass → residual **UNVERIFIED** for root-POST Java role list.

---

**A1-F4 — CONFIRMED — CLIENT WORKFLOW GUIDANCE mirroring a business rule**  
**Check verdict: VERIFIED**

`attendance-manager.tsx` L184–186 — client requires correction reason ≥ 5 characters before POST. Same rule encoded in BFF Zod schema `CorrectAttendanceSchema` (`corrections/route.ts` L22). Java attendance correction path also requires reason (domain); exact Java min-length **UNVERIFIED** in this pass (searched controller/entity serialization; did not finish full domain validator read).

---

**A1-F5 — CONFIRMED — CLIENT WORKFLOW GUIDANCE / BUSINESS DECISION (Zod shape validation at BFF)**  
**Check verdict: VERIFIED**

BFF routes parse bodies with Zod (e.g. `CreateCourseSchema` in `courses/route.ts` L12–19; `CreateBatchSchema` in `batches/route.ts` L10–21) and return 400 without calling gateway. This is client-tier validation of payload eligibility. Java services re-validate (e.g. course `CourseValidationException` for mandatory `courseCode` / positive `totalCredits`).

---

### A2 — Direct and indirect database access

**A2-F1 — CONFIRMED — INDIRECT DB access on every ACD desk via role resolution**  
**Check verdict: VERIFIED**

Path (example courses desk):

`college/courses/page.tsx` → `createClient()` (Supabase Auth client) → `resolveUserRole(supabase)` → `frontend/src/lib/auth/resolve-role.ts` imports `query` from `@/lib/db` (L4) → `frontend/src/lib/db.ts` `getDbPool()` / `query()` using `pg` Pool with `SUPABASE_JDBC_URL` / `CAMPX_JDBC_URL` (+ user/password env vars) → PostgreSQL.

Executable queries in `resolve-role.ts` include (non-exhaustive):

- L139–141 `plat.subscription_allows_access`
- L190–197 `plat.platform_admins`
- L255–267 `iam.user_profiles` + `iam.role_assignments` / `iam.roles`
- L335 / L380 / L548 `core.tenants` / `core.colleges`

Same `resolveUserRole` is called from all scoped ACD pages and ACD BFF routes audited. This **bypasses API Gateway (:8080)** for identity/role/subscription data.

**Label:** INDIRECT (desk → resolveUserRole → `@/lib/db` → PostgreSQL). Not domain ACD table CRUD, but still Next.js → DB outside gateway.

---

**A2-F2 — CONFIRMED — Domain ACD reads/writes route via Gateway (majority path)**  
**Check verdict: VERIFIED**

Server pages use `fetchFromGateway` to `/api/v1/academics/...` (e.g. courses L31, attendance sessions L32, batches L40). BFFs for courses/subjects/curricula/assessments/calendar/resources/analytics/batches/timetable (and attendance **report**) call `fetchFromGateway`.

Search for `@/lib/db` **imports inside** scoped ACD desk/BFF folders (`frontend/src/app/(dashboard)/college/{courses,subjects,...}` and `frontend/src/app/api/college/{same}`): **NOT FOUND** as direct imports (only a comment in `attendance/report/route.ts` L20 stating no `@/lib/db`). Domain path uses gateway.

---

**A2-F3 — NOT FOUND — Direct Supabase/Postgres ORM usage for ACD domain entities in desk folders**  
**Check verdict: NOT FOUND**

Searched ACD desk/API folders for `@/lib/db`, `Pool(`, `DATABASE_URL`, raw table writes. No domain repository found under those folders. Supabase `createClient` usage observed for **session/auth only**, then role resolution or gateway.

---

### A3 — Consistency of API calls

**A3-F1 — CONFIRMED — Two competing gateway-call patterns**  
**Check verdict: VERIFIED**

| Pattern | Mechanism | Auth to gateway | Used by (ACD) |
| --- | --- | --- | --- |
| **Majority (Pattern M)** | `fetchFromGateway` / `buildGatewayHeaders` in `frontend/src/lib/api/gateway-client.ts` | Adds `Authorization: Bearer <Supabase access token>`; strips spoofable `X-User-*` from extras | Server pages for all scoped desks; BFFs: courses, subjects, curricula, assessments, academic-calendar, learning-resources, academic-analytics, batches, timetable, timetable/entries, attendance/**report** |
| **Deviation (Pattern D)** | Ad-hoc `fetch(GATEWAY_BASE_URL + ...)` with hand-built headers | Sets `X-User-Id`, `X-Tenant-Id`, `X-User-Role` (and optional `X-College-Id`); **no Bearer** in the audited attendance sessions/records/corrections routes | `api/college/attendance/sessions/route.ts`, `records/route.ts`, `corrections/route.ts` |

Evidence Pattern D: `sessions/route.ts` L14, L61–74; `corrections/route.ts` L71–86; `records/route.ts` L77–85. Fallback identity literal `'00000000-0000-0000-0000-000000000001'` when `userId` missing (`sessions/route.ts` L63).

When `campx.internal.auth.enabled` is true (default), gateway requires JWT before proxy (`ReverseProxyHandler.java` L263–271). Pattern D therefore fails closed at gateway unless auth is disabled — **architectural inconsistency**, not a second authorized channel.

**Client-browser pattern:** Managers call same-origin BFF `/api/college/...` via `fetch` (no shared typed client).

**Base URL:** Both patterns use `API_GATEWAY_URL` \|\| `NEXT_PUBLIC_GATEWAY_URL` \|\| `http://localhost:8080`.

**Error handling:** Pattern M often maps `GatewayAuthError` → 401 RFC-style JSON; Pattern D maps upstream into problem-like JSON with `type`/`title`/`detail` inconsistently vs gateway `ErrorResponse` (`status`/`error`/`errorCode`/`message`).

---

## Check A outcome

**DECISION NEEDED**

**Decision:** Treat Next.js `@/lib/db` role resolution and Pattern-D attendance BFFs as **blocking** for “UI independence / UI never direct to DB / single gateway ingress,” or formally accept them as temporary deviations with an expiry.

**Options:**

1. **Strict independence:** Route role resolution through gateway `/api/v1/auth/me` (or equivalent) only; migrate attendance sessions/records/corrections BFFs to `fetchFromGateway` (Bearer only); keep local role gates as PRESENTATION/coarse UX only.  
2. **Documented dual-path:** Keep `@/lib/db` for UI session mapping and Pattern D until a named cutover story; accept that UI is not gateway-independent for authz context.  
3. **Hybrid:** Keep UI role cache via DB for latency, but require Pattern M for all gateway calls immediately (fix Pattern D first).

Most serious confirmed concern: **A2-F1** (indirect DB) combined with **A3-F1** (attendance BFFs without JWT).

---

# CHECK B — OpenAPI and contract readiness

## B findings

### B1 — Published specifications (ACD-related Java services)

Searched `services/**/pom.xml` for `springdoc` / `swagger`: **NOT FOUND** (no springdoc dependency in academic/attendance/analytics/lms poms audited).  
Searched for `/v3/api-docs` or swagger endpoint wiring in api-gateway and ACD controllers: **NOT FOUND**.

| Service | OpenAPI? | Evidence |
| --- | --- | --- |
| subject-management-service (ACD-03) | **partial** | Committed `services/academic-services/subject-management-service/openapi.yaml` (OpenAPI 3.0.3). No springdoc runtime. Paths use `/api/v1/academics/subjects`; controller normalizes those to `/api/v1/subjects` (`SubjectController.java` L169–170) — gateway-facing paths align with spec. Staleness: spec documents rich version/CO-PO/syllabus ops that exist in controller routing; full operation-by-operation parity not exhaustively diffed → residual risk of stale detail. |
| curriculum-service (ACD-02) | **partial** | Committed `services/academic-services/curriculum-service/openapi.yaml`. Paths listed as `/api/v1/curricula`; FE/gateway consume `/api/v1/academics/curricula` (controller aliases both — `CurriculumController.java` L137–140). Spec `servers` entry `http://localhost:8080/api/v1/curricula` looks incorrect vs gateway root. |
| course-management-service | **no** | No `openapi.yaml` under service; no springdoc in pom. |
| batch-management-service | **no** | Same. |
| timetable-management-service | **no** | Same. |
| academic-calendar-service | **no** | Same. |
| assessment-mapping-service | **no** | Same. |
| attendance-service | **no** | Same (pom grep). |
| analytics-service | **no** | Same. |
| learning-resource-service | **no** | Same. |

**B1 verdict: VERIFIED (partial coverage only).**

### B2 — Gateway OpenAPI aggregation

**B2-F1 — NOT FOUND**  
Searched `api-gateway/src/main/java` for springdoc/swagger/openapi/api-docs: **NOT FOUND**. Gateway exposes health and `/api/v1/auth/me` plus reverse proxy — no aggregated OpenAPI surface found.

**Check verdict: NOT FOUND.**

### B3 — How frontend types are defined

**B3-F1 — CONFIRMED — MANUALLY AUTHORED (local component types + ad-hoc mapping)**  
**Check verdict: VERIFIED**

- No OpenAPI generator config in `frontend/package.json` / scripts (`openapi-typescript`, `orval`, `swagger-codegen`, `@hey-api`: **NOT FOUND**).  
- Types live beside UI: e.g. `CourseRow` in `courses-manager.tsx` L6–14; `CalendarRow` imported from `calendar-manager`; batch page uses `any[]` with field aliases (`batchCode || code`).  
- BFF validation schemas are Zod objects authored by hand (`CreateCourseSchema`, etc.).  
- Mapping code defensively accepts multiple JSON shapes (`c.courseCode || c.code`), evidence of hand-synced contracts.

**Label: MANUALLY AUTHORED** (not GENERATED; not COPIED from a generator header).

### B4 — Three-endpoint comparison

Three matching samples are **not** proof of system-wide consistency.

#### Sample 1 — List/create courses (course-management-service)

| Layer | Location |
| --- | --- |
| Java controller | `CourseController.handleListCourses` / create handler ~L543–584 |
| Java model | `CourseModels.Course` — `courseCode`, `courseName`, `totalCredits`, `status`, … |
| TS type | `CourseRow` in `courses-manager.tsx` L6–14; page mapper `courses/page.tsx` L35–42 |

| Aspect | Match / mismatch |
| --- | --- |
| Field names | **Partial match:** Java emits both `courseCode`/`code`, `courseName`/`name`, `totalCredits`/`credits`. TS prefers camelCase with fallbacks. |
| Envelope | **Mismatch:** Java list returns `{"courses":[...]}` (L566–583). FE expects `data.data` array or top-level array (`page.tsx` L34). `courses` key is not read → empty list if only `courses` is present. |
| Types | credits: Java `double`; TS `number \| string`. status: string both sides. |
| Nullability | departmentId may be `""` in Java JSON; TS maps to string `'—'`. |
| Dates | create response includes numeric `createdAt` epoch; `CourseRow.updatedAt` optional string — weak alignment. |

#### Sample 2 — List batches (batch-management-service)

| Layer | Location |
| --- | --- |
| Java | `BatchController` GET list ~L275–305; `serializeBatch` L637–660; envelope `formatSuccessResponseWithPagination` L927–933 → `{"success":true,"data":[...],"meta":{page,pageSize,totalCount}}` |
| TS | `batches/page.tsx` L45–57 — reads `data.data`; maps `batchCode`, `name`, `status`, uses `departmentId`/`courseId` as display “program” |

| Aspect | Match / mismatch |
| --- | --- |
| Envelope | **Match** on `data` array + pagination meta. |
| Fields | **Match** on `id`/`batchId`, `batchCode`, `name`, `courseId`, `status`, `capacity`, `semesterNo`, nested `sections`. |
| Extra Java fields | `rosterCount`, `courseActive`, `version`, `academicYear` — unused by desk mapping. |
| Display misuse | FE labels `departmentId` as `program_name` — semantic mismatch (presentation), not wire mismatch. |

#### Sample 3 — Attendance sessions (attendance-service)

| Layer | Location |
| --- | --- |
| Java | `AttendanceController` serialize `AttendanceSessionEntity` ~L809–814: `id`, `tenantId`, `sectionId`, `sessionDate`, `startTime`, `endTime`, `status` |
| TS | `attendance/page.tsx` L40–54 maps many optional aliases (`sessionDate`/`attendanceDate`, subject/faculty display fields) |

| Aspect | Match / mismatch |
| --- | --- |
| Core fields | **Match** on id, sessionDate, start/end time, status. |
| Enrichment | FE expects `subjectName`, `facultyName`, `presentCount`, etc. — **not** in session entity JSON shown; falls back to placeholder strings. |
| Dates | Java `LocalDate`/`LocalTime` stringified; FE treats as strings. |
| Envelope | Page accepts `data.data` or raw array — attendance list envelope **UNVERIFIED** end-to-end in this pass (controller has multiple list serializers). |

**B4 limitation:** Only three consumed pairs compared. Course envelope mismatch is a concrete contract risk for UI independence tooling.

---

## Check B outcome

**DECISION NEEDED**

**Decision:** Whether UI independence work requires a **generated** contract from living OpenAPI (and gateway aggregation), or continues with manually authored Zod/TS types.

**Options:**

1. Author/generate OpenAPI for all ACD services consumed by desks, publish via gateway, generate FE types.  
2. Keep manual types but freeze a checked-in contract pack and CI drift checks.  
3. Defer codegen until after Pattern M / role-resolution gateway cutover (Check A).

Most serious: **no springdoc**, **most ACD services have no committed OpenAPI**, and **course list envelope already mismatches FE parsers**.

---

# CHECK C — JWT (signed login token) and HMAC (shared-secret request signature)

## C findings

### C1 — JWT (signed login token)

**C1-F1 — CONFIRMED — Issuance and validation**  
**Check verdict: VERIFIED**

| Step | Component | Evidence |
| --- | --- | --- |
| Issue | Supabase Auth (GoTrue) via browser/BFF | `frontend/src/app/(auth)/login/page.tsx` ~L106 `supabase.auth.signInWithPassword`; test path `api/auth/test-session` uses same sign-in |
| Edge validate (Gateway) | `api-gateway/.../SupabaseJwtValidator.java` | ES256 + JWKS; rejects non-ES256; checks `iss`, `aud=authenticated`, `exp`, optional `nbf`, `sub` UUID; requires `app_metadata.tenant_id` (L270–286) |
| Edge validate (Next.js) | `frontend/src/lib/auth/jwt-verifier.ts` | Local ES256 verify with embedded public JWK (not a shared secret); used by `resolveUserRole` / cookie extract |
| Claims used at gateway | `sub` (user id), `app_metadata.tenant_id`; role **not** trusted from JWT after identity resolution | `ReverseProxyHandler` L289–318 replaces claims with `JdbcIdentityResolver` business role / college |
| Claims used in FE | session cookie / JWT for user id; role from PostgreSQL via `resolveUserRole` | `resolve-role.ts` |

Secrets loading (names only): gateway issuer `CAMPX_SUPABASE_JWT_ISSUER` / `campx.supabase.jwt.issuer`; JWKS URL `CAMPX_SUPABASE_JWKS_URL` / derived from issuer. Optional legacy `SUPABASE_JWT_SECRET` exists in config but ES256 path does not use HMAC JWT secrets (`GatewayHmacSecurityConfig` comments; validator ignores HS256).

Public JWK material is hard-coded in `jwt-verifier.ts` L18–26 (public key coordinates — not reported as a secret value).

### C2 — HMAC (shared-secret request signature)

**C2-F1 — CONFIRMED — Create / canonical / verify**  
**Check verdict: VERIFIED**

| Item | Fact | Evidence |
| --- | --- | --- |
| Creates signature | API Gateway when forwarding with verified claims | `ReverseProxyHandler.proxyRequest` L483–508 |
| Canonical string | `timestamp + ":" + method + ":" + path + ":" + userId + ":" + tenantId + ":" + bodySHA256` | `GatewayHmacProtocol.buildCanonicalPayload` L83–99 |
| Includes | HTTP method, path (downstream URL path), body SHA-256, timestamp, userId, tenantId | Same |
| Does **not** include | Query string as separate component, nonce, raw JWT, role string, college id (college set as header but not in canonical) | Protocol L70–99; college header set L496–498 separately |
| Algorithm / encoding | HMAC-SHA256; UTF-8 bytes of canonical string; lowercase hex | `calculateHmac` L109–121 |
| Secret storage / load | Env `CAMPX_INTERNAL_SECRET` or property `campx.internal.secret`; fail-fast if auth enabled and missing | `GatewayHmacSecurityConfig.getInternalSecret` L65–78 |
| Timestamp tolerance | Default **60 seconds** (`DEFAULT_REPLAY_WINDOW_SECONDS`); override `CAMPX_INTERNAL_REPLAY_WINDOW_SECONDS` / `campx.internal.replay.window.seconds` | L38, L85–98 |
| Replay protection | Window check only; **nonce store NOT FOUND** in `GatewayHmacProtocol` / shared verifier | Searched protocol + `logger/.../GatewayHmacVerifier.java` |
| Comparison | Constant-time via `MessageDigest.isEqual` | `constantTimeEquals` L131–137 |
| Verifies | Each Java service `GatewayHmacVerifier` (shared logger package or service-local copy) before domain handlers | e.g. `logger/.../GatewayHmacVerifier.java` L67–116; attendance/course/batch controllers call verify |

### C3 — Two request scenarios (sequence from code)

Actual gateway sequence (`ReverseProxyHandler.handle`): CORS/OPTIONS → health/auth/me short-circuit → **route resolve** → **JWT validate** (if internal auth on) → **identity resolution** → **CADM rate limit** (path-group only) → **proxy** (strip client identity headers → inject verified identity → **HMAC sign** → downstream). Downstream then **HMAC verify** then domain authz.

#### Scenario 1 — Unauthenticated client (no valid JWT, no HMAC)

**C3-S1 — CONFIRMED**  
**Check verdict: VERIFIED** (when `campx.internal.auth.enabled=true`, default)

1. Request **reaches** gateway listener (:8080).  
2. JWT validation throws `JwtValidationException` (`GATEWAY_MISSING_AUTH` / invalid token) — `ReverseProxyHandler` L263–271.  
3. Response: HTTP status from exception (typically **401**); body `ErrorResponse` JSON with `status`, `error`/`title`, `errorCode`/`code`, `message`, `path`, `traceId` (`ErrorResponse.toJson` L113–125).  
4. Proxy/HMAC **not** performed → request **does not** reach Java service.  

If internal auth were disabled, trail differs (optional JWT parse; client headers may forward) — production default is enabled; disabled mode not exercised live (read-only).

#### Scenario 2 — Valid JWT, client lacks HMAC secret (e.g. mobile)

**C3-S2 — CONFIRMED**  
**Check verdict: VERIFIED**

HMAC secret is **not** required of external clients. Clients present Bearer JWT to gateway; gateway alone holds `CAMPX_INTERNAL_SECRET` and signs downstream requests.

1. Request reaches gateway with `Authorization: Bearer …`.  
2. Gateway validates JWT → resolves identity → proxies with gateway-created `X-Gateway-Timestamp` / `X-Gateway-Signature` + injected `X-User-*`.  
3. Java service verifies HMAC; processes if grants allow.  
4. Client without secret still succeeds for domain calls **as long as JWT is valid and gateway signs**.  

**Contrast:** Attendance Pattern D BFFs that omit Bearer fail Scenario-2-style at step 2 (treated as Scenario 1) even though Next.js had a session — because the BFF did not forward the JWT.

### C4 — Dependencies investigated separately

#### C4-1 Identity propagation

**CONFIRMED — Depends on JWT → gateway identity resolution → HMAC-bound headers**  
**Verdict: VERIFIED**

- Client identity headers are stripped when auth on / claims present (`STRIPPED_INBOUND_HEADERS`, `ReverseProxyHandler` L474–480).  
- Gateway sets `X-User-Id`, `X-Tenant-Id`, `X-User-Role`, optional `X-College-Id` from verified identity, then HMAC binds userId+tenantId+body+method+path+timestamp.  
- Downstream verifiers read those headers **only after** HMAC success.  
- Does **not** depend on client possessing HMAC secret.

#### C4-2 Role resolution

**CONFIRMED — Dual systems**  
**Verdict: VERIFIED**

| Path | Depends on | Evidence |
| --- | --- | --- |
| Gateway → Java | JWT `sub` + **PostgreSQL** `iam.role_assignments` via `JdbcIdentityResolver` | `JdbcIdentityResolver.java` role queries; injected as `X-User-Role` |
| Next.js desks/BFF | JWT/session user id + **direct** `@/lib/db` role queries + `role-policy.ts` string roles | `resolve-role.ts`, `role-policy.ts` |
| Domain fine-grained authz | `iam.has_permission` under RLS/session context after HMAC identity | e.g. batch/attendance `UserSecurityContext` |

Role resolution for Java does **not** depend on HMAC algorithmically beyond trusting gateway-injected headers that HMAC protects. FE role resolution does **not** use HMAC.

#### C4-3 Rate limiting

**CONFIRMED — Gateway in-memory limiter; keyed by verified user id; CADM path groups only**  
**Verdict: VERIFIED**

- Applied in `ReverseProxyHandler` L321–334 **after** JWT/identity.  
- Key: `resolveRateLimitUserId` prefers JWT-verified user id; ignores client `X-User-Id` except test mode (`L723–734`).  
- Groups: only `/api/v1/cadm/01`…`06` (`GatewayRateLimiter.resolveRouteGroup` L91–113).  
- **ACD `/api/v1/academics/**` rate-limit group: NOT FOUND** (returns null → not limited by this component).  
- Config names: `campx.gateway.rateLimit.*` / `CAMPX_GATEWAY_RATE_LIMIT_*`.  
- Does not depend on HMAC; depends on JWT identity when present.

---

## Check C outcome

**OPEN QUESTION**

**Question:** For UI independence (including non-Next clients), is the **authoritative** session contract “Bearer JWT to gateway only,” with Next `@/lib/db` role mapping treated as a legacy BFF optimization to retire?

**Suggested owner:** Platform / API Gateway + Identity (IADM) owners jointly with ACD FE lead.  
**Resolve by:** Before any second client (mobile/desktop) is authorized against ACD APIs, and before declaring UI DB-independence.

Most serious factual tension: architecture intends JWT→gateway→HMAC→Java, but ACD attendance mutation BFFs omit JWT (Pattern D), and all desks still hit PostgreSQL via `resolveUserRole`.

---

# Carry-over list

1. Full per-operation OpenAPI vs controller diff for subject/curriculum specs (staleness).  
2. Java min-length / workflow parity for attendance correction reason (A1-F4).  
3. Timetable root POST Java role allow-list vs BFF college_admin-only gate (A1-F3).  
4. Attendance list/create response envelope exact shape vs page parsers (B4 sample 3 residual).  
5. Whether `SupabaseJwtValidator` requiring `app_metadata.tenant_id` blocks platform-admin JWTs on gateway (observed in code; out of ACD desk scope).  
6. Live read-only probes of Scenario 1/2 against a running stack — **not performed** (safe-command / no secret / no state-change rule).  
7. Non-ACD `@/lib/db` deviations elsewhere in frontend — out of scope; known architectural debt.  
8. Faculty attendance/timetable desks (`/faculty/...`) lightly sampled; not fully classified under A1.  
9. Dean (R07) vs Principal (R05) middleware prefix differences — recorded; deeper nav UX audit not done.  
10. This report itself is untracked until committed by explicit owner instruction.

---

*End of report. No code, configuration, lockfile, or database was modified by this audit except creation of this file.*
