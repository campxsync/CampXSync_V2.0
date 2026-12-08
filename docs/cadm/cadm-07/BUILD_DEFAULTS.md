# CADM-07 Audit & Compliance — Build Defaults

**Date:** 2026-12-07  
**Branch:** `feature/java-backend-integration`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`)  
**Governing sources:** `docs/user-stories/CADM-07_User_Stories.csv`, `docs/cadm/cadm-07/STEP0_REPORT.md`, CADM Architecture Design V2.0 §5.7  
**Note:** Blueprint V1.1 and Change-log files remain **NOT FOUND** on disk (STEP 0). CO mapping uses CSV references only.

---

## Service & route defaults

| Item | Value | Status |
|---|---|---|
| Service directory | `services/administration-services/cadm-07-audit-compliance-service` | **Verified (built)** |
| Proposed service name | `cadm-07-audit-compliance-service` | CSV US-003 → implemented |
| Port | `8113` | STEP 0 free → **verified registered** in `start_stack.ps1` / `Cadm07Server` |
| API Gateway prefix | `/api/v1/cadm/07` | **Verified** in `GatewayConfig.java` |
| Frontend desk | `/college/audit-compliance` | **Verified** (new; legacy `/college/audit` untouched) |
| Frontend BFF | `/api/college/audit-compliance` | **Verified** |
| Allowlist | `CAMPX_CADM07_ALLOWLIST` / `-Dcampx.cadm07.allowlist` | Empty default in code; DEV startup may set `R04,R05,R08,R31` |
| Fixture profile | `CAMPX_CADM07_TEST_FIXTURE` / `-Dcampx.cadm07.testFixture` | DEV default `true` in `start_stack.ps1` only |
| Fixture IDs | `CADM07_TEST_SYNTHETIC_AUDIT_EVENT`, `CADM07_TEST_SYNTHETIC_CONTROL` | CSV US-010 |
| Fixture banner | `TEST FIXTURE - SYNTHETIC DATA` | CSV US-010 |
| Permission keys | `cadm07.view`, `cadm07.search`, `cadm07.checklist.view`, `cadm07.history.view-all`, `cadm07.history.view-own` | Additive migration applied on DEV |
| Durable CADM-07 store | **None** | US-006 — no `cadm07` schema/tables |

---

## Owner decisions (updated 2026-12-07)

**Business decisions** for US-028 and US-031…US-037 are recorded in `OWNER_DECISION_REGISTER.md`.  
That recording is **not** implementation authorisation. See `IMPLEMENTATION_READINESS.md` (**0 / 8** ready).

### Still required before any HELD implementation wave

1. Supply Blueprint V1.1 + Change-log, or confirm CSV+Architecture govern authoritative CO-01…CO-34 text.
2. Publish Shared Audit **college-scoped READ** contract (US-031 / CC-01) — still PARK.
3. Publish IADM-07 published-control + college-applicability READ (US-032 / CC-02) — still PARK.
4. Formally establish Document/Evidence Storage ownership, object-access, upload/download/ZIP, limits, retention (US-033/037).
5. Map IAM/CADM-03 reviewer, approver, assignment, and new permission keys **without inventing** unapproved keys (US-034…037). Faculty = **R10**.
6. Authorise CADM-07 **metadata-store** designs (history / submission / remediation / notes) separately from constrained V1 “no durable store”.
7. Set retention **durations** and name the platform retention enforcer (US-028 / US-036).
8. Confirm whether **R05 — Principal** should have any Compliance Activity History visibility (omitted in corrected US-028 table).
9. Confirm UX message wording (US-009 OWNER-OPEN; recommended defaults shipped).
10. Constrained V1 commit when ready (`APPROVED CADM-07 COMMIT`) — separate from HELD wave auth.

**Role naming (resolved):** R04 College Administrator · R05 Principal · R08 HOD · R10 Faculty · R31 Registrar (RBAC Matrix V3.0).

---

## Explicit non-goals of constrained V1 (unchanged until implementation authorisation)

- Real shared-audit search (US-031 — business decided; **contract missing**)
- Real IADM-07 checklist (US-032 — business decided; **contract missing**)
- Evidence / remediation / notes / download-export (US-033…US-037 — business decided; **contracts/IAM missing**)
- Compliance Activity History visibility (US-028 — business decided; **store/retention duration missing**)
- Kafka, workers, schedulers, queues
- Gateway-level limiter build (service-level limiter only; gateway group `cadm07` registered for future use)
