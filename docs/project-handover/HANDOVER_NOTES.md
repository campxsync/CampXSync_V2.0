# CampXSync Handover Notes (Human-Maintained Wave Context)

This file holds ONLY human-maintained narrative context that cannot be derived automatically from repository CSVs, code, migrations, or git history.
`scripts/docs/generate_handover_pack.py` reads these named sections and injects them into the generated handover pack. When a new domain or wave starts (e.g., Examination, Finance/Accounts, Communications), update these sections here — **no Python edits are needed**.

---

## ACTIVE_WAVE_SUMMARY

- **Active Wave:** HRMS Wave (`HRM-01` through `HRM-08`) on `feature/java-backend-integration` against DEV Supabase `azulbaxszsqxymqmlwfe`.
- **Completed & DEV-Verified (`HRM-01` .. `HRM-08`, `:8115`–`:8122`):**
  - **HRM-01** Employee Information (`:8115`): `65` stories (`14` Demo-verified / `47` API-ready / `4` HELD), `14` `FORCE RLS` tables, additive HRM-07 Option A hooks live.
  - **HRM-02** Leave Management (`:8116`): `78` stories (`15` Demo-verified / `58` API-ready / `5` HELD), `15` `FORCE RLS` tables + append-only ledger/history triggers.
  - **HRM-03** Attendance Management (`:8117`): `81` stories (`13` Demo-verified / `54` API-ready / `9` Partial / `5` HELD), `16` `FORCE RLS` tables + monthly partitions `p202610`–`p202712`.
  - **HRM-04** Performance Management (`:8118`): `68` stories (`7` Demo-verified / `43` API-ready / `14` Partial / `4` HELD), `10` `FORCE RLS` tables (`R04` explicitly denied per `D-RBAC-M12`).
  - **HRM-05** Payroll Fixation (`:8119`): `64` stories (`17` Demo-verified / `34` API-ready / `4` Partial / `4` Moved to `FIN-04` / `1` Arch / `4` HELD), Stitch UI closed (`12/12` desktop + `5/5` mobile Playwright), `32/32` Maven PASS, additive HRM-06/07 hooks live.
  - **HRM-06** Recruitment & Onboarding (`:8120`): `45` stories (`10` Demo-verified / `30` API-ready / `1` Arch / `4` HELD), `13` `FORCE RLS` tables, `R40 CANDIDATE` ratified (`4ea3a276`, `R30 GUEST` preserved).
  - **HRM-07** Exit Management (`:8121`): Gate `G6` complete (`2eb2707b` -> `f9f7d574` -> `f3abdff8` -> `53fe551c`, reconciled in `6a31a17a`); `47` stories (`37` Completed / `1` Arch / `5` Partial / `4` HELD); `13` `hrm.exit_*` `FORCE RLS` tables + `3` append-only SQLState `42501` triggers; `IT_MANAGER = R41` (`CXS-RBAC-AMD-HRM07-01`), `19` canonical `hrm07.*` keys, `R31` escalated `E3`, `hrm07-verify` (15/min burst 5), `16/16` Maven, `62/62` Gateway, `144/144` STM-06, `7/7` headed Playwright `1440x900`, `tsc --noEmit` 0 errors, `RESTART_PROOF.json` PASS.
  - **HRM-08** HR Analytics & Reports (`:8122`): Gates `G0`–`G6` complete (`7471659b` G0+G3 -> `ce25f278` G4 -> `26dcd8e6` G5 -> G6 close-out); `53` stories (`44` Completed / `1` Completed with variance [`US-050` p95 `2032 ms` vs `<= 800 ms`] / `2` Partial [`US-013`, `US-027`] / `1` Arch [`US-040`] / `5` HELD [`US-041`..`US-044`, `US-053`]); `11` `hrm.analytics_*` `FORCE RLS` tables + append-only `SQLState 42501` trigger; `14` canonical `hrm08.*` IAM keys; `k >= 5` + `l`-diversity + complementary suppression (`PARENT_TOTAL_FALLBACK`); `R28` read-only `/audit-trail`; `US-024` `asOfDate` stored on filing record only (run date effective until `HRM-01` adds historical roster); Stitch `1146753012265723044` inside `(dashboard)` shell; `18/18` Maven, `1/1` Gateway, `4/4` headed Playwright `1440x900`, `tsc --noEmit` 0 errors, `RESTART_PROOF.json` PASS.

---

## NEXT_SESSION_RESUME

**Resume Point: Next Wave Selection (`HRM-09` Training & Development / `COMM-01` Notification Service / `FIN-06` Payroll Execution)**

1. **`HRM-08` HR Analytics & Reports (`:8122`) is DEV-verified through Gate G6** on `azulbaxszsqxymqmlwfe` (`7471659b` G0+G3, `ce25f278` G4, `26dcd8e6` G5, Gate G6 close-out).
2. **HRM-01..HRM-08** are all built and DEV-verified. Two external services (`HRM-09` Training and `COMM-01` Notification Service) plus `CADM-02` outbox consumer remain the primary cross-module carry-overs.
3. **Git Policy:** Local commits only; never push without explicit owner authorization.

---

## PRE_REGISTRY_MODULES

| Code | Name | Status | Port & Prefix | Planned UI Routes | Notes |
|---|---|---|---|---|---|
| *(None — `HRM-08` promoted to `docs/MODULE_STATUS_REGISTRY.csv` on 2026-12-19)* | | | | | |

---

## OPEN_DISCREPANCIES

| ID | Scope | Description | Status & Next Action |
|---|---|---|---|
| **DISC-OPEN-01** | `HRM-04` (`:8118`) | `Hrm04DomainService.enforceDepartmentScopeIfHod` (L1216–1224) enforces `403 HRM04_HOD_DEPT_DENIED` on cross-department reads, but L1217 returns early if `ctx.getDepartmentId() == null`. Discovered read-only during `HRM-08` Gate G0 (`HRM08-OD-07`). | **OPEN (1-line carry-over)** — Fix in a dedicated `HRM-04` hardening pass to fail closed when HOD lacks `departmentId`. |
| **DISC-OPEN-02** | `HRM-08` (`:8122`) | Live DEV `iam.permissions` had `6` legacy draft `hrm08.*` keys (`2026-10-20`) and `0 / 14` canonical Blueprint V1.1.1 keys. | **RESOLVED (2026-12-19, `7471659b`)** — 14 canonical `hrm08.*` keys seeded via `20261214123000_hrm08_rbac_14_canonical_permissions.sql`; 6 legacy draft rows preserved untouched and ignored by HRM-08 code/RLS. |
| **DISC-OPEN-03** | External `Documentation\` Sync | External `D:\CampXSync\Documentation\` files outside `CampXSync_V2.0` need sync for `HRM-07` `IT_MANAGER (R41)` amendment (`CXS-RBAC-AMD-HRM07-01`) and `HRM-01` Option A status-handoff contract. | **OPEN (External Doc Sync)** — Repo copy `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` updated locally; sync external folder on next doc sweep. |
| **DISC-OPEN-04** | `STM-06` App-Layer KMS (`HRM08-OD-15`) | `STM-06` (`:8098`) relies on Supabase Storage platform AES-256 encryption at rest without a separate application-layer envelope KMS wrapper. | **OPEN (External Carry-Over)** — Tracked if regulatory policy requires app-layer envelope KMS beyond Supabase Storage AES-256. |
| **DISC-OPEN-05** | `CADM-07` & Legacy `@/lib/db` | Preserved from earlier audits: `CADM-07` Blueprint V1.1/Change-log files not found; legacy Next.js pages outside newer waves still reference `@/lib/db` (documented in `AGENTS.md`). | **OPEN (Tracked Platform Carry-Over)** — All new domain UIs enforce zero `@/lib/db` imports. |

---

## EXTERNAL_DEPENDENCIES

| External Service / Capability | Impacted Modules | Current State |
|---|---|---|
| **`COMM-01` Notification Service** | `HRM-07` (`US-010`, `019`, `026`, `029`), `HRM-08` (`US-027`), `HRM-02..06` | Unbuilt (`0` Java files). Services persist link-only notification events into `sys.outbox_events`. |
| **`CADM-02` Outbox Listener / Restore Consumer** | `HRM-06` (onboarding), `HRM-07` (`US-026`, `US-047`) | Unwired consumer for HR exit deactivation/restore outbox events. |
| **`HRM-09` Training & Development** | `HRM-04`, `HRM-06`, `HRM-08` (`US-013`, `US-047`) | Not deployed (`0` directories). `HRM-08` degrades gracefully with `sourceStatus: "UNAVAILABLE"`. |
| **`FIN-04` / `FIN-06` Finance & Payroll Execution** | `HRM-02`, `HRM-04`, `HRM-05` (`4` stories moved to `FIN-04`) | Unbuilt; `HRM-05` exposes sealed batch contracts ready for consumption. |
| **Kafka Event Bus & `IADM-05` DPDP Retention Contracts** | Platform-wide `HELD` stories across modules | Deferred/HELD pending Kafka infrastructure and domain retention execution contracts. |
