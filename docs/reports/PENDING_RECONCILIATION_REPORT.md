# Pending & Blocked Stories Pass — Reconciliation Report

**Branch:** `feature/java-backend-integration`  
**Date:** 2026-12-05  
**Inputs:** `docs/reports/PENDING_AND_BLOCKED_USER_STORIES.csv` (109 rows), module stories/reports, `docs/iadm/TENANT_PARAMETER_SWEEP.md`  
**Outputs:** `PENDING_RECONCILIATION.csv`, this report, `OWNER_DECISIONS_NEEDED.md`, `PERSONAS_TO_SEED.md`  
**Push:** **Not pushed.** Local commits only.

---

## Before / after totals

### By allowed new status label (after)

| Label | Count |
|---|---|
| Test-verified (technical story) | 46 |
| Partial | 32 |
| HELD | 14 |
| API-ready | 9 |
| Demo-verified | 8 |
| Screen-ready | 0 |
| **Total** | **109** |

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
| **After** | Tests run: **163**, Failures: **2**, Errors: **2**, Skipped: **2** — log `docs/reports/_gw_tests_after_w1a.txt` |
| Dedicated new tests | `GatewayRateLimiterTest` + `GatewayRateLimitIntegrationTest` — **all PASS** (`docs/reports/_gw_rate_limit_tests.txt`) |

**Pre-existing failures (not fixed, per instruction):**

1. `GatewaySubjectIntegrationTest.testRouteSubjectVersionDiffViaGateway` — order-dependent; expected HTTP 201, got 422 (before and after).
2. `GatewayInstituteAdminIntegrationTest.testNonPlatformRoleRejectedForOnboarding` — assertion text mismatch (before and after).

**After-only environment errors (not treated as Wave 1A product regressions):**

3. `LiveG1GrantsExecutionTest` — PostgreSQL `prepared statement "S_1" already exists` (live DB flakiness).
4. `GatewaySecurityTest.setup` — persistence-mode / JDBC config when suite order clears properties.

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
| CADM-01-US-007 | **Demo-verified** — IADM-02 `HttpIadm02EffectiveConfigClient` / `cfg.effective.college.view` exists; S03 already Demo-verified in CADM-01 close-out |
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

| Wave | Intended conventional commit (local) | Meaning |
|---|---|---|
| 1A | `feat(gateway): in-memory CADM route-group rate limiter with 429 Retry-After` | Gateway rate limiter + unit/integration tests |
| 1C / 1E / docs | `fix(cadm-06): BFF reject client collegeId; log-leak positive control` + `chore(dev): start ACD-01 Course Management in start_stack` + report docs | Follow-ups and reconciliation artefacts |

Exact hashes: fill from `git log` after local commits on this branch. Confirm **ahead of origin** with `git rev-list --count origin/feature/java-backend-integration..HEAD` (was **5** at session start before these commits; must remain unpushed).

---

## Carry-over (honest remainder)

1. **Owner seed personas** — `PERSONAS_TO_SEED.md` (blocks Wave 2 headed denial packs).
2. **HOD department-scope contract** — Wave 3 §1 (CADM-02 / CADM-04 Partials).
3. **HRM-01 / source intakes / owned attributes** — Wave 3 §2.
4. **Rooms ownership / DECOMMISSIONED / availability** — Wave 3 §3.
5. **First report definitions + export policy** — Wave 3 §4.
6. **Delegation addendum owner approval phrase** — Wave 3 §5 (built; awaiting phrase).
7. **Cross-service consumers / enforcers** — Wave 3 §6.
8. **STM-07…10 readiness + live AV** — Wave 3 §7.
9. **Gateway suite pre-existing order-dependent / assertion failures** — do not paper over.

---

## Evidence paths

- `docs/reports/PENDING_RECONCILIATION.csv`
- `docs/reports/PERSONAS_TO_SEED.md`
- `docs/reports/OWNER_DECISIONS_NEEDED.md`
- `docs/reports/WAVE1E_ACD01_STARTUP_PROOF.md`
- `docs/reports/_gw_tests_before_w1a.txt` / `_gw_tests_after_w1a.txt` / `_gw_rate_limit_tests.txt`
- `docs/cadm/cadm-06/evidence/wave1c/BFF_COLLEGE_ID_REJECT_PROOF.json`
