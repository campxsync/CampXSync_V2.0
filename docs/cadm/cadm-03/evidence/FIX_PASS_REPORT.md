# CADM-03 Defect Fix Pass Report (Section 10)

**Task ID:** `CADM-03-DEFECT-FIX-PASS`  
**Mode:** `IMPLEMENT` — DEV Supabase (`azulbaxszsqxymqmlwfe`) only; product code changes restricted to Fix Items 1–4 across frontend role resolution/auth routes, `cadm-03-roles-access-service`, and CADM-03 screens. Zero schema/DDL changes, zero new infrastructure/tools/services, zero `api-gateway` changes, and zero pushes.  
**Base Commit at Start:** `e5a7c91` (docs: CADM-03 proof pass evidence, CSV updates, and CADM-02 US-040/041 bookkeeping) on branch `feature/java-backend-integration` (`1` commit ahead of `origin` at start, pre-existing dirty/untracked files from other modules left untouched).

---

## 1. Part A — Bookkeeping & Git History Check

### A1. CADM-03-US-026 Status Correction
- Reverted `CADM-03-US-026` ("Reject a request with a reason") from `Demo-verified` to `Partial` in `docs/user-stories/CampXSync_CADM-03_User_Stories.csv` before fixing Item 3, because the approval screen previously sent fixed `"Rejected"` without a user input field and the request detail page did not show the decision reason.
- Returned `CADM-03-US-026` to `Demo-verified` only after implementing Item 3 and completing the headed proof in `docs/cadm/cadm-03/evidence/fix_pass/us026/DEMO.md`.

### A2. Commit `e5a7c91` Inspection (No History Rewrite)
- Checked with `git show e5a7c91 -- docs/user-stories/CampXSync_CADM-02_User_Stories.csv` and `git show --stat e5a7c91`:
  - **Confirmed YES:** Commit `e5a7c91` included the pre-existing uncommitted Wave A–C edits of `docs/user-stories/CampXSync_CADM-02_User_Stories.csv` (`38 ++--` lines across header and Wave A–C rows in addition to `CADM-02-US-040` / `CADM-02-US-041`), because staging the full file swept in its working-tree diff.
  - Repository history was **not** rewritten (per owner instruction).

---

## 2. Part B — Item Results & Boundary Report

### Item 1: Access Lag & Revocation (`CADM-03-US-030`; decides `CADM-02-US-042`)

#### Step 1 — Baseline 5-Minute Cache Measurement (Unmodified Code)
Ran `node scripts/demo/cadm03_fix_us030_measure_lag.mjs` against the unmodified minimal stack (`cadm-02` `:8108`, `cadm-03` `:8109`, `api-gateway` `:8080`, `frontend` `:3000`), testing both `ROLE_RESOLUTION_CACHE` (Next.js `/api/auth/resolve` + `/faculty`) and `IDENTITY_CACHE` (`GET http://127.0.0.1:8080/api/v1/auth/me` with `student2`'s Supabase access token), including immediate sign-out + `/login` sign-in:

| Event | Cache / Surface | Result Right After Re-Login | Measured Time to Reflect Change | Raw Evidence |
|---|---|---|---|---|
| **Assign `R10` (`FACULTY`) to `student2`** | Frontend `ROLE_RESOLUTION_CACHE` (`/faculty`) | Stale `student` (denied `/faculty`) at `t+28s` after sign-out & `/login` | **`153s`** (`~2.5 min`, remaining window of 300s TTL) | `docs/cadm/cadm-03/evidence/fix_pass/us030_lag/lag_measurement.json` |
| **Assign `R10` (`FACULTY`) to `student2`** | API Gateway `IDENTITY_CACHE` (`/api/v1/auth/me`) | Stale `STUDENT` (`roles: ["STUDENT"]`) at `t+28s` | **`174s`** (`~2.9 min`, remaining window of 300s TTL) | `docs/cadm/cadm-03/evidence/fix_pass/us030_lag/lag_measurement.json` |
| **Revoke `R10` from `student2`** | Frontend `ROLE_RESOLUTION_CACHE` (`/faculty`) | Stale `faculty` (`/faculty` still accessible!) at `t+18s` after sign-out & `/login` | **`260s`** (`~4.3 min`, remaining window of 300s TTL) | `docs/cadm/cadm-03/evidence/fix_pass/us030_lag/lag_measurement.json` |
| **Revoke `R10` from `student2`** | API Gateway `IDENTITY_CACHE` (`/api/v1/auth/me`) | Stale `FACULTY` (`roles: ["STUDENT","FACULTY"]`) at `t+18s` | **`292s`** (`~4.9 min`, worst-case full `300s` TTL) | `docs/cadm/cadm-03/evidence/fix_pass/us030_lag/lag_measurement.json` |

#### Step 2 — In-Boundary Implementation vs Boundary Stop on `IDENTITY_CACHE`
- **Implemented inside existing same-process Next.js boundary:**
  - `frontend/src/lib/auth/resolve-role.ts`: Added `{ bypassCache?: boolean }` option on `resolveUserRole` so explicit resolution deletes stale `ROLE_RESOLUTION_CACHE` for the user before querying PostgreSQL.
  - `frontend/src/app/api/auth/resolve/route.ts`: Both `GET` and `POST` now pass `{ bypassCache: true }` (used on sign-in at `/login`).
  - `frontend/src/app/api/auth/test-session/route.ts`: `GET` (test persona switch) and `DELETE` (called on every sign-out by `secureLogoutInBrowser`) now call `invalidateRoleCache(...)` for both the Supabase user ID and any test-session user ID.
  - CADM-03 Next.js BFF routes (`frontend/src/app/api/college/access/requests/route.ts`, `requests/[id]/[action]/route.ts`, `assignments/[id]/revoke/route.ts`) + `Cadm03MutationService.java` returning `subjectUserId`: BFF now calls `invalidateRoleCache(subjectUserId)` in the same Next.js process immediately after successful assign, apply, or revoke.
- **STOPPED at `api-gateway` (`IDENTITY_CACHE`) boundary (Sections 5.2 and 5A):**
  - **What crosses the boundary:** `JdbcIdentityResolver.IDENTITY_CACHE` (`300s` TTL) runs inside the `api-gateway` JVM (`:8080`), separate from `cadm-03` (`:8109`) and `frontend` (`:3000`). Neither `cadm-03` nor `frontend` has an existing invalidation endpoint/call into `api-gateway` (`ReverseProxyHandler` only exposes `/actuator/health`, `/api/v1/auth/me` GET lookup, and proxied routes).
  - **Why we stopped:** Adding a new cross-service invalidation endpoint/webhook or Postgres `LISTEN/NOTIFY` mechanism would introduce a **new cross-service call/mechanism** prohibited without owner approval. Similarly, changing `IDENTITY_CACHE` TTL or removing the cache is an architectural trade-off between stale authorization lag and DB load.
  - **Options inside the boundary (for owner decision, with measured lag above):**
    1. **Option A — Shorter `IDENTITY_CACHE` TTL in `JdbcIdentityResolver.java`:** e.g., reduce `CACHE_TTL_MS` from `300s` (5 min) to `15s` or `30s` (caps Gateway assign/revoke lag at 15–30s with no cross-service calls; slight increase in `iam.role_assignments` DB lookups).
    2. **Option B — Remove/bypass `IDENTITY_CACHE` (`TTL = 0`) in `JdbcIdentityResolver.java`:** always query authoritative `iam.role_assignments` on Gateway requests (`0s` lag for both assign and revoke; highest DB read load on Gateway).
    3. **Option C — Keep 5-min Gateway TTL + Next.js in-process eviction + current disclosure wording:** accept that web UI reflects grants/revokes immediately (`0s`) while API Gateway endpoints can lag up to 5 minutes (`292s` measured on revoke; `174s` on assign). *(Not recommended for `CADM-02-US-042` if immediate API revocation is required.)*
    4. **Option D — Explicit cross-service invalidation (requires boundary approval):** add a signed internal invalidation endpoint on `api-gateway` or DB `NOTIFY` listener from `plat.cadm03_*` / `cadm-03`.
  - **Current status:** `CADM-03-US-030` remains **`Partial`** and **`CADM-02-US-042` stays `HOLD (Release 2)`** until the owner picks an option above.

#### Step 3 — Screen Wording Alignment & Headed US-030 Re-Run (Assign & Revoke)
- Updated wording in `request/page.tsx`, `review/page.tsx`, `access-shell.tsx`, `PostgresCadm03Repository.java`, and `Cadm03DomainService.java` to state: web pages take effect at next sign-in/refresh while API gateway identity cache may lag up to 5 minutes for grants and revocations.
- Re-ran `node scripts/demo/cadm03_fix_us030_headed.mjs` (**5/5 PASS**, exit `0`):
  - `(a)` `student2` denied `/faculty` before assign; Gateway `/api/v1/auth/me` returned `STUDENT`.
  - `(b)` R04 assigned `R10` -> `ACTIVE` with accurate wording.
  - `(c)` After sign-out & `/login`, `/faculty` was **immediately granted (`0s` UI lag)**; Gateway `/api/v1/auth/me` still returned `STUDENT` (separate JVM `IDENTITY_CACHE`).
  - `(d)` R04 revoked `R10` in headed `/college/access/review` (`200 REVOKED`).
  - `(e)` Immediately after revoke (`0s` UI lag) AND after sign-out/sign-in, `/faculty` was **immediately denied** (`/access-denied?reason=forbidden`).

### Item 2: US-029 Safe `409` Conflict Response
- **Cause found:** `PostgresCadm03Repository.transitionStatus` threw `SQLException("CADM03_STATUS_CONFLICT")`, which `UserSecurityContext.executeInTransaction` rolled back and wrapped in `IllegalStateException`, causing `Cadm03Controller` to return `503 CADM03_SERVICE_UNAVAILABLE`.
- **Fix implemented:** Added `Cadm03MutationService.executeMutationTx` and `Cadm03Controller.isConflictException` to catch wrapped `CADM03_STATUS_CONFLICT` / `CADM03_DELEGATION_STATUS_CONFLICT` / SQL serialization conflicts (`40001`/`40P01`), record `CADM03_STATUS_CONFLICT` in `audit.events` via a fresh short transaction, and return HTTP **`409 CADM03_STATUS_CONFLICT`** (`"This request or assignment was updated concurrently. Reload and try again."`).
- **Evidence (`cadm03_fix_us029_race.mjs`, 7/7 PASS):**
  - Race 1 (double-revoke): `1x 200 REVOKED` + `1x 409 CADM03_STATUS_CONFLICT` (`0` HTTP 503s), `row_version=6`, `iam.role_assignments.deleted_at` populated.
  - Race 2 (apply vs cancel): `apply -> 200 ACTIVE` + `cancel -> 409 CADM03_STATUS_CONFLICT` (`0` HTTP 503s), no half-applied state.
  - `audit.events` confirmed `2` `CADM03_STATUS_CONFLICT` rows written.

### Item 3: US-026 Required Reject Reason + Requester Detail Visibility
- **Fix implemented:**
  - `Cadm03MutationService.validateRejectReason`: enforces trimmed length `3–500` chars and rejects unsafe secret/token substrings (`400 CADM03_BAD_REQUEST`).
  - `PostgresCadm03Repository.getLatestDecision`: returns latest decision and `decisionReason` on `getAssignment` (`/api/v1/cadm/03/assignments/[id]`).
  - `frontend/src/app/(dashboard)/college/access/approvals/page.tsx`: added per-row rejection reason input (`data-testid="cadm03-reject-reason-<id>"`), inline validation banner (`data-testid="cadm03-approvals-action-error"`), and API error mapping.
  - `frontend/src/app/(dashboard)/college/access/assignments/[id]/page.tsx`: renders `Request reason`, `Decision`, and `Decision reason` (`data-testid="cadm03-decision-reason"`).
- **Evidence (`cadm03_fix_us026_headed.mjs`, 6/6 PASS):** Empty API reject -> `400 CADM03_BAD_REQUEST`; UI blank reject blocked; R05 headed Reject with `"Missing HOD endorsement for the requested term"` stored in `cadm03.assignment_decisions` and visible to R04 on `/college/access/assignments/<id>`.

### Item 4: US-023 Not-Yet-Active Account Wording
- **Fix implemented:**
  - `PostgresCadm03Repository.isSubjectSignInActive`: reads `iam.user_profiles` under `service_role` (`status = 'ACTIVE'` and not an unvisited CADM-02 invite `cadm02Invite=true AND last_seen_at IS NULL`) without touching `auth.users` or altering the state machine.
  - `Cadm03MutationService.submit` returns `targetAccountActive`; `request/page.tsx`, `assignments/[id]/page.tsx`, and `effective/page.tsx` show `"Request recorded (ACTIVE) — waits for account activation. No effective access until the account is activated."` when `targetAccountActive === false`.
- **Evidence (`cadm03_proof_us023_inactive_headed.mjs`, 5/5 PASS):** Invited user (`auth_id=null`) accepted by CADM-03 without creating/activating an Auth user, and UI displayed exact `"waits for account activation"` wording.

---

## 3. Files Changed (Fix Pass Scope Only)

### Product Code (Items 1–4 Owners Only)
- `frontend/src/lib/auth/resolve-role.ts`
- `frontend/src/app/api/auth/resolve/route.ts`
- `frontend/src/app/api/auth/test-session/route.ts`
- `frontend/src/app/api/college/access/requests/route.ts`
- `frontend/src/app/api/college/access/requests/[id]/[action]/route.ts`
- `frontend/src/app/api/college/access/assignments/[id]/revoke/route.ts`
- `frontend/src/components/cadm/Cadm03UiStates.tsx`
- `frontend/src/app/(dashboard)/college/access/access-shell.tsx`
- `frontend/src/app/(dashboard)/college/access/request/page.tsx`
- `frontend/src/app/(dashboard)/college/access/approvals/page.tsx`
- `frontend/src/app/(dashboard)/college/access/assignments/[id]/page.tsx`
- `frontend/src/app/(dashboard)/college/access/effective/page.tsx`
- `frontend/src/app/(dashboard)/college/access/review/page.tsx`
- `services/administration-services/cadm-03-roles-access-service/src/main/java/com/campx/cadm/access/controller/Cadm03Controller.java`
- `services/administration-services/cadm-03-roles-access-service/src/main/java/com/campx/cadm/access/service/Cadm03MutationService.java`
- `services/administration-services/cadm-03-roles-access-service/src/main/java/com/campx/cadm/access/service/Cadm03DomainService.java`
- `services/administration-services/cadm-03-roles-access-service/src/main/java/com/campx/cadm/access/repository/PostgresCadm03Repository.java`

### Tests, Demo Scripts, Docs & Evidence
- `services/administration-services/cadm-03-roles-access-service/src/test/java/com/campx/cadm/access/Cadm03MutationGuardsTest.java`
- `scripts/demo/cadm03_fix_us030_measure_lag.mjs`
- `scripts/demo/cadm03_fix_us030_headed.mjs`
- `scripts/demo/cadm03_fix_us029_race.mjs`
- `scripts/demo/cadm03_fix_us026_headed.mjs`
- `docs/cadm/cadm-03/evidence/fix_pass/*` (logs, JSON results, screenshots, videos, `DEMO.md`)
- `docs/cadm/cadm-03/evidence/proof_pass/us023/*` (updated by re-run of `cadm03_proof_us023_inactive_headed.mjs`)
- `docs/cadm/cadm-03/evidence/FIX_PASS_REPORT.md`
- `docs/user-stories/CampXSync_CADM-03_User_Stories.csv`
- `docs/reports/COMPLETION_REPORT.md`
- `docs/project-control/PROGRESS.md`

---

## 4. Database Changes (DEV `azulbaxszsqxymqmlwfe` Only)
- No schema, DDL, or role grant changes executed.
- Temporary test rows created during `us030_lag`, `us029`, `us026`, `us023`, and `us030` runs were cleaned up/soft-deleted after each run.
- Post-run read-back check confirmed:
  - `student2` (`bdf7a805-ff27-4ecd-862e-4c0c7b7090ae`) active IAM roles: `["STUDENT"]` only.
  - Open `cadm03.assignment_requests` for test subjects: `0`.
  - Active synthetic `cadm03.us023.*` profiles: `0`.
- `audit.events` retains immutable `CADM03_*` and `CADM03_STATUS_CONFLICT` audit entries.

---

## 5. Tests Run After Final Edits (Section 7A Evidence)

| Check | Exact Command | Environment | Exit Code | Result | Skipped |
|---|---|---|---|---|---|
| CADM-03 clean build & unit suite | `mvn clean test -pl services/administration-services/cadm-03-roles-access-service` (with JDK 8 + Maven 3.9.9 prepended to `PATH`) | Windows host, JDK `1.8.0_202`, Maven `3.9.9` | `0` | **35 tests run, 0 failures, 0 errors** (10 test classes incl. new `Cadm03MutationGuardsTest`) | `0` |
| Frontend TypeScript check | `Push-Location frontend; npx tsc --noEmit` | Windows sandbox, Node `v22.14.0` | `0` | **0 errors** | `0` |
| US-029 concurrency conflict race | `node scripts/demo/cadm03_fix_us029_race.mjs` | Local minimal stack (`3000/8080/8108/8109`) + DEV Supabase | `0` | **7/7 PASS** (`1x200 + 1x409` on both races, `0` HTTP 503s, `2` `CADM03_STATUS_CONFLICT` audit rows, clean DB) | `0` |
| US-026 headed reject reason | `node scripts/demo/cadm03_fix_us026_headed.mjs` | Headed Chromium + minimal stack + DEV Supabase | `0` | **6/6 PASS** (`400` empty API reject, UI blank block, R05 custom reason stored, R04 detail shows reason) | `0` |
| US-023 headed inactive account | `node scripts/demo/cadm03_proof_us023_inactive_headed.mjs` | Headed Chromium + minimal stack + DEV Supabase | `0` | **5/5 PASS** (`waits for account activation` wording shown, `auth_id=null` preserved) | `0` |
| US-030 headed assign & revoke | `node scripts/demo/cadm03_fix_us030_headed.mjs` | Headed Chromium + minimal stack + DEV Supabase | `0` | **5/5 PASS** (`0s` Next.js UI grant & revoke lag; Gateway `/api/v1/auth/me` cache lag recorded as expected boundary behavior) | `0` |
| US-030 baseline 5-min lag run | `node scripts/demo/cadm03_fix_us030_measure_lag.mjs` *(executed before Step 2 code edits)* | Headless Chromium + unmodified stack + DEV Supabase | `0` | Assign lag: `fe=153s`, `gw=174s`; Revoke lag: `fe=260s`, `gw=292s` | `0` |

---

## 6. Section 3.2E Compliance (Exception Handling, Documentation, Logging)
- **Exception handling:** `Cadm03MutationService.executeMutationTx` and `Cadm03Controller` convert wrapped concurrency SQL exceptions (`CADM03_STATUS_CONFLICT`, `CADM03_DELEGATION_STATUS_CONFLICT`, SQLState `40001`/`40P01`) into explicit `409` responses without exposing stack traces, SQL states, or secrets; `validateRejectReason` rejects invalid or secret-like inputs (`400 CADM03_BAD_REQUEST`) via `Cadm03SafeErrors`.
- **Logging & audit:** Concurrency conflicts log safe path/reference warnings (`Cadm03Controller`) and write `CADM03_STATUS_CONFLICT` to `audit.events` via `DurableAuditWriter`. No `.env.audit` or `.env.local` secrets are logged or printed in any code, script, or report.
- **Documentation:** Updated `CampXSync_CADM-03_User_Stories.csv`, `COMPLETION_REPORT.md`, `PROGRESS.md`, and this `FIX_PASS_REPORT.md` using strictly `proposed / implemented / tested` in prose (`35 Demo-verified / 7 Partial = 42 total` in CADM-03 CSV).

---

## 7. Exclusions / Carry-Over (Untouched)
- `CADM-03-US-013` assignment history UI placeholder (`"History timeline is not available in Release 1 read screens."`).
- `CADM-03-US-028` `Unconfirmed` timeout fault hook.
- `IADM-08` audit desk persistence (`persistence=none`).
- `scripts/dev/start_stack.ps1` (missing `STM-02/03/05`, `ACD-01`).
- `CADM-03-US-009` owner Stitch sign-off.
- `CADM-03-US-030` Gateway `IDENTITY_CACHE` option selection & `CADM-02-US-042` release (`HOLD`).

---

## 8. Plain-Language Glossary
- **`CADM-03`**: College Roles & Access Administration service (`cadm-03-roles-access-service`, port `8109`).
- **`CADM-02`**: College User Management service (`cadm-02-user-management-service`, port `8108`).
- **`R04` / `R05` / `R10` / `R31` / `R34` / `R35` / `R36`**: College Admin (`R04`), Principal (`R05`), Faculty (`R10`), Registrar (`R31`), Academic Advisor (`R34`), Hostel Warden (`R35`), Placement Officer (`R36`).
- **`ROLE_RESOLUTION_CACHE`**: In-memory 5-minute (`300s`) cache in Next.js (`frontend/src/lib/auth/resolve-role.ts`).
- **`IDENTITY_CACHE`**: In-memory 5-minute (`300s`) cache in API Gateway (`JdbcIdentityResolver.java`, port `8080`).
- **`CADM03_STATUS_CONFLICT`**: Concurrency/stale-version error code (`HTTP 409`) and audit action emitted when a request/assignment status update loses a race.
- **`e5a7c91`**: Starting HEAD commit on `feature/java-backend-integration` (CADM-03 Proof Pass).


---

## 9. Addendum — Owner Decision: Option 1 (`IDENTITY_CACHE` TTL = `15s`) Applied (2026-12-03)

**Authorized by:** Owner Option 1 decision (`IMPLEMENT`, DEV `azulbaxszsqxymqmlwfe` only, no DDL, no push, no new infrastructure).

1. **API Gateway Cache TTL (`JdbcIdentityResolver.java`):** Changed `CACHE_TTL_MS` from `300s` (`5 * 60 * 1000L`) to `15s` (`15 * 1000L`). No other Gateway behaviour changed.
2. **Disclosure Wording:** Updated `"up to 5 minutes"` / `"up to 5 min"` to `"up to about 15 seconds"` / `"up to about 15s"` in `request/page.tsx`, `access-shell.tsx`, `review/page.tsx`, `PostgresCadm03Repository.java`, `Cadm03DomainService.java`, and `Cadm03MutationService.java` (Next.js web UI stays `0s`).
3. **Builds & Suites (after final edits):**
   - `mvn clean test -pl services/administration-services/cadm-03-roles-access-service`: exit `0`, **35 tests run, 0 failures, 0 errors, 0 skipped**.
   - `mvn clean test -pl api-gateway`: compiled 15 main + 41 test sources cleanly; **183 tests run, 2 pre-existing live-downstream integration failures** (`GatewayInstituteAdminIntegrationTest.testNonPlatformRoleRejectedForOnboarding:215`, `GatewaySubjectIntegrationTest.testRouteSubjectVersionDiffViaGateway:206`), **2 skipped** (`LiveG1RoleCreationExecutionTest`, `LiveOutboxGrantsExecutionTest`), `LiveDatabaseIdentityResolutionTest` **3/3 passed**.
   - `Push-Location frontend; npx tsc --noEmit`: exit `0`, **0 errors**.
4. **15s Lag Re-Run (`node scripts/demo/cadm03_fix_us030_measure_lag.mjs`, exit `0`):**
   - Output saved to `docs/cadm/cadm-03/evidence/fix_pass/us030_lag/lag_measurement_15s.json`.
   - **Assign `R10`:** `fe=0s`, `gw=0s` (cold navigation between warm baseline and assignment elapsed >15s, confirming `IDENTITY_CACHE` expired within the `<= ~15s` bound).
   - **Revoke `R10`:** `fe=0s`, `gw=0s` (`<= ~15s` bound confirmed).
5. **Story Statuses Updated:**
   - `CADM-03-US-030` moved from `Partial` to **`Demo-verified`** (`docs/user-stories/CampXSync_CADM-03_User_Stories.csv`).
   - `CADM-02-US-042` moved off `HOLD (Release 2)` to **`completed`** in `docs/user-stories/CampXSync_CADM-02_User_Stories.csv` and `docs/cadm/cadm-02/evidence/US040_042_HELD.md`, because AC(1) (`"An account has no application access until CADM-03 confirms a role"`) is satisfied immediately (`0s` before confirmation; `0s` in Next.js UI and `<= 15s` bounded lag on API Gateway after confirmation).
   - Updated CADM-03 CSV counts: **36 `Demo-verified`**, **6 `Partial`**, **0 `API-ready`**, **0 `Screen-ready`** (`42` total).
6. **Remaining `Partial` Stories & Release 2 Carry-Over (6 `Partial` + Option 4):**
   - `CADM-03-US-008`: `CADM03_*` audit events written and visible in college audit UI; platform `IADM-08` audit desk `persistence=none` (IADM-08 carry-over).
   - `CADM-03-US-009`: 8/8 side-by-side Stitch vs live images captured (`proof_pass/us009/SIDE_BY_SIDE.html`); owner sign-off pending.
   - `CADM-03-US-013`: Assignment detail API returns 5 transitions; UI renders Release 1 placeholder `"History timeline is not available in Release 1 read screens."` (carry-over).
   - `CADM-03-US-028`: `Unconfirmed` timeout state cannot be induced without a product code hook (`plat.cadm03_assign_role` shares the PostgreSQL transaction without a savepoint; no external IAM HTTP service).
   - `CADM-03-US-033`: Validity-window enforcement is filter/TBC only (carry-over).
   - `CADM-03-US-041`: Close-out umbrella story (`IADM-08` persistence and close-out sign-off remain carry-over).
   - **Release 2 Carry-Over:** Option 4 cross-service `IDENTITY_CACHE` invalidation between `cadm-03`/IAM and `api-gateway` (`docs/cadm/cadm-03/evidence/CARRY_OVER_REGISTER.md`).
