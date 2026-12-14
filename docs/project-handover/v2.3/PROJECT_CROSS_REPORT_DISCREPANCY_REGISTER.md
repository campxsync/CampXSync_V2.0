# CampXSync Cross-Report Discrepancy Register (V2.3)

- **Inspection date:** `2026-12-14`
- **Baseline HEAD:** `6a31a17a` (`feature/java-backend-integration`)
- **Source of Human-Tracked Items:** `docs/project-handover/HANDOVER_NOTES.md` (`OPEN_DISCREPANCIES`)

---

## 1. Automated Reconciliation Status (2026-12-14)
- All 12 documents in `docs/project-handover/v2.3/` were generated programmatically by `scripts/docs/generate_handover_pack.py` from live repository CSVs, `GatewayConfig.java`, `GatewayRateLimiter.java`, `database/migrations/`, `frontend/src/app/`, `frontend/src/middleware.ts`, and `git` metadata.
- Untracked SQL migrations in `database/migrations/` (`4` files) are automatically separated and tagged `DRAFTED - NOT APPLIED TO DEV`.

---

## 2. Open / Tracked Discrepancies & Carry-Overs

| ID | Scope | Description | Status & Next Action |
|---|---|---|---|
| **DISC-OPEN-01** | `HRM-04` (`:8118`) | `Hrm04DomainService.enforceDepartmentScopeIfHod` (L1216–1224) enforces `403 HRM04_HOD_DEPT_DENIED` on cross-department reads, but L1217 returns early if `ctx.getDepartmentId() == null`. Discovered read-only during `HRM-08` Gate G0 (`HRM08-OD-07`). | **OPEN (1-line carry-over)** — Fix in a dedicated `HRM-04` hardening pass to fail closed when HOD lacks `departmentId`. |
| **DISC-OPEN-02** | `HRM-08` (`:8122`) | Live DEV `iam.permissions` currently has `6` legacy draft `hrm08.*` keys (`2026-10-20`: `export`, `manage`, `review`, `view`, `view.all`, `write`) with over-grants on `R04`/`R08`, and `0 / 14` canonical Blueprint V1.1.1 keys (`R29`, `R28`, `R27` have `0` bindings). | **OPEN (Targeted by Gate G3 SQL)** — Preserve 6 legacy rows untouched (ignored by `HRM-08` code/RLS); seed 14 canonical keys via patched `20261214123000_hrm08_rbac_14_canonical_permissions.sql`. |
| **DISC-OPEN-03** | External `Documentation\` Sync | External `D:\CampXSync\Documentation\` files outside `CampXSync_V2.0` need sync for `HRM-07` `IT_MANAGER (R41)` amendment (`CXS-RBAC-AMD-HRM07-01`) and `HRM-01` Option A status-handoff contract. | **OPEN (External Doc Sync)** — Repo copy `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md` updated locally; sync external folder on next doc sweep. |
| **DISC-OPEN-04** | `STM-06` App-Layer KMS (`HRM08-OD-15`) | `STM-06` (`:8098`) relies on Supabase Storage platform AES-256 encryption at rest without a separate application-layer envelope KMS wrapper. | **OPEN (External Carry-Over)** — Tracked if regulatory policy requires app-layer envelope KMS beyond Supabase Storage AES-256. |
| **DISC-OPEN-05** | `CADM-07` & Legacy `@/lib/db` | Preserved from earlier audits: `CADM-07` Blueprint V1.1/Change-log files not found; legacy Next.js pages outside newer waves still reference `@/lib/db` (documented in `AGENTS.md`). | **OPEN (Tracked Platform Carry-Over)** — All new domain UIs enforce zero `@/lib/db` imports. |

---
