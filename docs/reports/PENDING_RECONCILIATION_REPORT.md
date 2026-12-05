# Pending & Blocked Stories Pass — Reconciliation Report

**Branch:** `feature/java-backend-integration`  
**Date:** 2026-12-05  
**Inputs:** `docs/reports/PENDING_AND_BLOCKED_USER_STORIES.csv` (109 rows), module stories/reports, `docs/iadm/TENANT_PARAMETER_SWEEP.md`  
**Outputs:** `PENDING_RECONCILIATION.csv`, this report, `OWNER_DECISIONS_NEEDED.md`, `PERSONAS_TO_SEED.md`  
**Push:** **Not pushed.** Local commits only.

---

## Before / after totals

### By allowed new status label

| Label | Before this pass (approx. after HOD wiring) | After demo-personas + owner defaults (2026-12-05 evening) |
|---|---|---|
| Test-verified (technical story) | 43 | 43 |
| Partial | 22 | 17 |
| HELD | 14 | 14 |
| API-ready | 13 | 13 |
| Demo-verified | 16 | 21 |
| Screen-ready | 1 | 1 |
| **Total** | **109** | **109** |

### Stories whose status changed this pass

| Story | Plain-language | Was | Now | Evidence |
|---|---|---|---|---|
| CADM-05-US-025 | Nine roles denied on Campus Resources | Partial | Demo-verified | `demo_personas_denial_headed.mjs` named R07/R24/R28/R34/R35/R38/R39 steps |
| CADM-06-US-012 | Only eligible roles get Reporting | Partial | Demo-verified | same runner + System Admin (R02); allowlist empty by default in code |
| IADM-02-US-033 | Delegation Step 0 inventory | Partial | Demo-verified | Owner close-out on existing `DELEGATION_CLOSE_OUT.md` |
| IADM-02-US-042 | Renew an expiring delegation | Partial | Demo-verified | Named renew step `05a_r01_renew.png` |
| IADM-02-US-047 | Headed delegation demo | Partial | Demo-verified | `evidence/delegation/DEMO.md` 8/8; CADM-01 live lookup |
| IADM-02-US-048 | Close-out hand-off to CADM-01 | Partial | Demo-verified | Owner section 5 defaults 2026-12-05 |

CADM-04-US-009 and US-049 stay **Partial** (assigned-classes gap / no operator queue). HELD stories keep HELD; Notes updated with “default accepted 2026-12-05”.

### Fix-pass relabel (2026-12-05)

| Story | Was | Now | Why |
|---|---|---|---|
| CADM-06-US-011 | Test-verified (technical story) | API-ready | Catalogue/empty-state screen; no US-011-named headed step |
| CADM-06-US-022 | Test-verified (technical story) | API-ready | Run-result screen; no US-022-named headed step |
| CADM-06-US-030 | Test-verified (technical story) | API-ready | Controls screen; no US-030-named headed step |
| CADM-01-US-007 | Demo-verified | API-ready | No headed step owned by US-007 (S03 belongs to US-014/US-019) |
| CADM-04-US-039 | Demo-verified | Screen-ready | Unit lifecycle proven; headed RESULTS only names "R04 Quality finding raised", not a lifecycle transition |
| CADM-02 User Management | — | unchanged | Test-verified rows are technical (no screen) |
| CADM-04 Directory | — | other Demo-verified rows keep named headed evidence (US-024/034/037) |

### By prior pending-CSV status (before — raw labels)

| Prior label | Count |
|---|---|
| API-ready | 52 |
| Partial (all variants / blocked / by design / STM / AV) | ~31 |
| HELD | 11 |
| Screen-ready | 6 |
| Other (PARKED, DEFERRED, Report delivered, Not applicable, Test-verified, partially completed) | ~9 |

### By module (after — new status)

Module roll-ups are in `PENDING_RECONCILIATION.csv` (filter `Story ID` prefix). Headline moves:

- **Wave 1A:** CADM-05-US-029 and CADM-06-US-028 → Test-verified (Gateway rate limiter).
- **Wave 1B:** Most API-ready technical rows → Test-verified with named tests; several Screen-ready Directory/Profile/Reporting rows → Demo-verified citing existing headed steps.
- **Wave 1D:** CADM-01-US-007 → Demo-verified (IADM-02 effective-config contract live); CADM-04-US-047 remains Partial (no CADM-02 operator queue / R38).
- **Wave 2:** Persona headed packs remain Partial (`PERSONAS_TO_SEED.md`).
- **Wave 3 / closed-without-work:** HELD or Partial with named owner/infra gaps; no builds.

---

## What changed and why

### Wave 1A — API Gateway rate limiter

Built an **in-memory, per-Gateway-instance** limiter keyed by authenticated user (or `X-User-Id` in test mode) and CADM route group (`cadm01`…`cadm06`).

| Behaviour | Evidence |
|---|---|
| Burst past limit → HTTP 429 + `Retry-After` | `GatewayRateLimitIntegrationTest.burstReturns429WithRetryAfterAndHealthExempt` |
| Normal traffic passes | Same + `GatewayRateLimiterTest.normalTrafficWithinLimitPasses` |
| Health exempt | `/actuator/health` returns 200 while CADM-05 limited |
| Limits independent per user / group | `GatewayRateLimiterTest.limitsAreIndependentPerUser` / `…PerRouteGroup` |
| CADM limits from configuration | System properties `campx.gateway.rateLimit.cadm01`…`cadm06` (and env `CAMPX_GATEWAY_RATE_LIMIT_CADM0x`) — not hard-coded |

**Important:** Counters are **per Gateway JVM only** (no Redis/shared store).

### Gateway suite before / after Wave 1A

| Run | Result |
|---|---|
| **Before** | Tests run: **183**, Failures: **2**, Errors: **0**, Skipped: **2** — log `docs/reports/_gw_tests_before_w1a.txt` |
| **After (polluted)** | Tests run: **163**, Failures: **2**, Errors: **2**, Skipped: **2** — log `docs/reports/_gw_tests_after_w1a.txt` |
| Dedicated new tests | `GatewayRateLimiterTest` + `GatewayRateLimitIntegrationTest` — **all PASS** |

**Pre-existing failures (not fixed, per instruction):**

1. `GatewaySubjectIntegrationTest.testRouteSubjectVersionDiffViaGateway` — plain language: “subject version-diff via Gateway” — expected HTTP 201, got 422.
2. `GatewayInstituteAdminIntegrationTest.testNonPlatformRoleRejectedForOnboarding` — plain language: “non-platform role must be rejected for onboarding” — assertion text mismatch.

**After-only errors (fixed in fix-pass):**

3. `GatewaySecurityTest.setup` — caused by rate-limit tests clearing `campx.persistence.mode` (dropped ~20 Security tests). **Fixed:** teardown always restores mode to prior value or surefire default `test`.
4. `LiveG1GrantsExecutionTest` — PostgreSQL `prepared statement "S_1" already exists` (live DB flakiness; intermittent).

### Fix-pass Gateway suite (property restore + identity keying)

| Run | Result | Log |
|---|---|---|
| **Run 1** | Tests run: **194**, Failures: **2**, Errors: **0**, Skipped: **2** | `docs/reports/_gw_tests_fixpass_run1.txt` |
| **Run 2** | Tests run: **194**, Failures: **2**, Errors: **1** (LiveG1 prepared-statement flake only; `GatewaySecurityTest` 30/30 PASS), Skipped: **2** | `docs/reports/_gw_tests_fixpass_run2.txt` |
| **Confirm** | Tests run: **194**, Failures: **2**, Errors: **0**, Skipped: **2** | `docs/reports/_gw_tests_fixpass_run3_confirm.txt` |

Target met: ≥183 + new rate-limit tests (**194**), same 2 pre-existing failures, **0 new product errors** from rate-limit pollution.

**Limiter key safety**

| Proof | Test (plain language) |
|---|---|
| Production keys on verified JWT `sub` only; rotating client `X-User-Id` still 429 | `verifiedIdentityIgnoresRotatingClientUserIdHeader` — “Same real session keeps hitting 429 even if the client lies about X-User-Id” |
| Test-mode `X-User-Id` key unreachable in production mode | `productionModeDoesNotUseClientUserIdHeader` — “Without a verified JWT in production mode, every caller shares the anon bucket” |
| Test-mode burst / health exempt | `burstReturns429WithRetryAfterAndHealthExempt` |

**Default limits (when env/props unset):** window **60 seconds**, **120** requests per window for each of `cadm01`…`cadm06`. Headed CADM-05/CADM-06 proofs and normal screens stay under that budget (no accidental 429 in those packs).

### Wave 1B — prove existing work

Re-ran module suites (2026-12-05):

| Module | Result |
|---|---|
| IADM-02 Platform Configuration | **21/21 PASS** |
| CADM-01 College Profile | **23/23 PASS** |
| CADM-02 User Management | **75/75 PASS** |
| CADM-04 Directory | **21/21 PASS** |
| CADM-06 Reporting | **16/16 PASS** |
| Frontend `npx tsc --noEmit` | **0 errors** |

User-facing stories with existing headed evidence were upgraded to **Demo-verified** with named steps (CADM-01 US-019; CADM-04 US-024/034/035/037/039; CADM-06 US-035). No new design round. Technical stories use **Test-verified (technical story)** — not inflated Demo-verified.

### Wave 1C — Reporting follow-ups

| Item | Evidence |
|---|---|
| (a) BFF ignores client college id | `frontend/src/app/api/college/reports/route.ts` returns `400 CADM06_CLIENT_COLLEGE_ID_REJECTED`; proof `scripts/dev/cadm06_bff_college_id_reject_proof.mjs` → `docs/cadm/cadm-06/evidence/wave1c/BFF_COLLEGE_ID_REJECT_PROOF.json` |
| (b) Log-leak positive control | `Cadm06S4ExportScheduleAndLogTest.noSyntheticRowMarkersAppearInLogsOrErrors` asserts markers **in API body**, then **absent** from captured logs |

### Wave 1D — re-check gated stories

| Story | Outcome |
|---|---|
| CADM-01-US-007 | **API-ready** (fix-pass relabel) — IADM-02 effective-config client exists; no US-007-owned headed step |
| CADM-04-US-047 | **Partial** — CADM-04 stores link requests locally; **no** CADM-02/shared-IAM operator queue; R38 not in `.env.audit` |

### Wave 1E — Course Management (ACD-01) in `start_stack.ps1`

Startup-script only. Proof: `docs/reports/WAVE1E_ACD01_STARTUP_PROOF.md` — LISTEN on :8083, probe `401` (auth challenge; no `/health` on ACD-01), clean teardown, **no leftover** port/process.

### Wave 2 — personas

`docs/reports/PERSONAS_TO_SEED.md` written at start. End check of `.env.audit`: only `HOD_EMAIL` among requested roles; **R02/R07/R24/R28/R34/R35/R38/R39 still missing**. Headed proofs for CADM-05-US-025, CADM-06-US-012, CADM-04-US-009/049 → **carry-over Partial**.

### Closed without work

CADM-02-US-025 (provider limit), IADM-02-US-031 (parked), IADM-02-US-038 (deferred), CADM-03-US-028 (already Test-verified), CADM-01-US-020 (deferred) — see CSV notes.

### Wave 3

Documented only in `OWNER_DECISIONS_NEEDED.md`. **Delegation addendum reconcile:** catalogue is OWNER-APPROVED and code is built in DEV; pending CSV “build after approve” is stale — **do not rebuild**.

---

## Commits by wave (plain-language)

| Wave | Commit | Meaning |
|---|---|---|
| 1A | `ff17412` = Gateway in-memory CADM route-group rate limiter (HTTP 429 + Retry-After, health exempt, per-user) | Closes CADM-05-US-029 / CADM-06-US-028 Gateway carry-over |
| 1C / 1E / docs | `e2637a7` = Reporting BFF rejects client college id; log-leak positive control; ACD-01 in start_stack; 109-story reconciliation files | Wave 1C–1E + Wave 2/3 documentation |

**Ahead of origin:** **16** (`git rev-list --count origin/feature/java-backend-integration..HEAD`). **Nothing pushed.**

### HOD department-scope pass (2026-12-05)

| Item | Plain-language label | Status |
|---|---|---|
| ACD-01 contract | Course Management publishes Head of Department departments | Already present; consumers pull |
| CADM-02 / CADM-04 / CADM-06 clients | User Management, Directory, Reporting ask ACD-01 with verified identity; fail closed if empty/error | Wired |
| DEV seed | Link existing `hod.campx@gmail.com` to one real college department; mark synthetic; rollback script | Applied (`HOD_R08_SEED_LEDGER.json`) |
| Headed 1440×900 | R08 proof for CADM-02 US-009/015/018/019/031/035/037 and CADM-04 US-013/040 | Demo-verified (`hod_department_scope` 16/16) |
| CADM-06 report run | Real definition for HOD | Carry-over (none exists; synthetic desk open only) |

Local commits (this pass): `9903f3a` CADM-06 ACD-01 pull · `230a3a8` DEV synthetic seed · `ceeffcf` headed proof · `497888a` PENDING Demo-verified labels.

---

## Carry-over (honest remainder)

1. **Wave-2 demo personas** — **done** (`@campx-demo.test`; proof `DEMO_PERSONAS_PROOF.md`).
2. **HOD department-scope (CADM-02 / CADM-04)** — **closed** (Demo-verified earlier today).
3. **College delegation addendum (IADM-02 US-033…048)** — **closed** on existing evidence; **US-038 stays HELD/deferred**.
4. **CADM-04-US-009** — Partial: Academic assigned-classes contract still absent.
5. **CADM-04-US-049** — Partial: no CADM-02 operator link-request queue.
6. **CADM-06 R08 report-run / CR-01…03 / export policy** — HELD by owner default (section 4); do not build.
7. **HRM-01 / source intakes / owned attributes** — HELD by owner default (section 2); do not build.
8. **Rooms ownership / DECOMMISSIONED / availability** — HELD by owner default (section 3); do not build.
9. **Cross-service consumers / enforcers** — HELD by owner default (section 6); do not build.
10. **STM-07…10 readiness + live antivirus** — HELD by owner default (section 7); do not build.
11. **Gateway suite pre-existing 2 failures / 0 errors** (194 tests on fix-pass runs) — do not paper over.

---

## Evidence paths

- `docs/reports/PENDING_RECONCILIATION.csv`
- `docs/reports/PERSONAS_TO_SEED.md`
- `docs/reports/OWNER_DECISIONS_NEEDED.md`
- `docs/reports/WAVE1E_ACD01_STARTUP_PROOF.md`
- `docs/reports/_gw_tests_before_w1a.txt` / `_gw_tests_after_w1a.txt` / `_gw_rate_limit_tests.txt`
- `docs/cadm/cadm-06/evidence/wave1c/BFF_COLLEGE_ID_REJECT_PROOF.json`
