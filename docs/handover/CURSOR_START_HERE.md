# Cursor Handover — Start Here
**Document:** `docs/handover/CURSOR_START_HERE.md`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`), Local Windows Host  
**Governing Branch:** `feature/java-backend-integration`  
**Last current-state refresh:** 2026-12-13 (HRM-07 Pre-Build RBAC Matrix Amendment `CXS-RBAC-AMD-HRM07-01` — `IT Manager (R41)`, `Registrar (R31)` Escalated `E3` Cell & 19 Canonical `hrm07.*` Keys Seeded on DEV; 240/240 IAM/Gateway Tests PASS)

---

## What to do next

1. HRM-01 (`:8115`) through HRM-06 (`:8120`) are built and DEV-verified on `azulbaxszsqxymqmlwfe`; HRM-07 RBAC foundation (`CXS-RBAC-AMD-HRM07-01`: `IT Manager = R41`, `Registrar R31 -> hrm07.interview.read_escalated`, 19 canonical `hrm07.*` keys) is applied on DEV and committed locally.
2. Next HRM / Finance wave per owner prompt (e.g., `HRM-07` Exit Management Service `:8121` build, `HRM-08` HR Analytics, or `FIN-06` Payroll Execution).
3. Review carry-over register in `docs/reports/HRM06_BUILD_REPORT.md` & `docs/reports/HRM05_BUILD_REPORT.md`.

Do **not** use `docs/archive/` for status, approvals or instructions.

---

## 1. Current State in 10 Bullets (context)

1. **Branch:** `feature/java-backend-integration` — HRM-01..HRM-06 (`:8115`–`:8120`) built & DEV-verified; HRM-07 RBAC amendment `CXS-RBAC-AMD-HRM07-01` (`IT Manager = R41`, 19 `hrm07.*` keys, `R04` anti-escalation block, 240/240 IAM/Gateway tests green) applied on DEV `azulbaxszsqxymqmlwfe`.
2. **HRM-05 Payroll Fixation:** Service `:8119`, Gateway `/api/v1/hrm/05` + `hrm05` limiter, 16 `hrm.*` `FORCE RLS` tables + append-only snapshot/ack triggers, 14 V1.1 `hrm05.*` IAM keys + `R27` `SERVICE_CLIENT`, UI `/college/payroll-fixation/*` & `/my/compensation` (64 stories: 10 Demo-verified / 49 API-ready / 1 Architecture-Constraint / 4 HELD).
3. **STM-06 evidence path live:** upload/download/ZIP via HMAC → `:8098` → Supabase `student-documents`; size from decoded Base64; ZIP entry ACL (college + HOD dept).
4. **Headed live:** `node scripts/demo/cadm07_live_headed.mjs` → **19 pass / 0 fail** (US-028/031–037 + SoD + HOD gate).
5. **Live RLS:** `Cadm07LiveRlsIntegrationTest` **9/9** on DEV; retention duration still owner-unconfigured.
6. **F2 corrective:** still uncommitted; separate approval track.
7. **Dev DB only:** `azulbaxszsqxymqmlwfe`.
8. **No push** without explicit owner phrase.
9. **Allowlist DEV:** R04,R05,R08,R10,R31 via start_stack / service flags.
10. **Next:** `APPROVED CADM-07` / `… COMMIT`, or `CHANGES CADM-07`.

---

## 2. File Map & Project Artifacts

- **IADM-04 S5:** `docs/iadm/IADM-04_S5_Report.md`, evidence `docs/iadm/iadm-04/evidence/s5/`
- **Headed:** `node scripts/demo/iadm04_s5_headed.mjs`; 4a: `node scripts/demo/iadm04_s5_evidence_4a_headed.mjs`
- **R03 DEMO seed:** `scripts/dev/iadm04_seed_r03_demo.mjs` (password only in gitignored `.local/seed_accounts.json`)
- **Progress / next task:** `docs/project-control/PROGRESS.md`, `docs/prompts/NEXT_TASK.md`
- **Architecture & Rules:** `AGENTS.md` and `.cursor/rules/*.mdc`

---

## 3. Ten Most Important Lessons Learned

1. **Never Bypass the Gateway (for new work):** Legacy `@/lib/db` is a documented deviation, not a pattern to extend.
2. **Column Size Invariants:** `stu.lifecycle_history.action` is `VARCHAR(64)`.
3. **Status State Machine:** No `ON_LEAVE` → `ON_LEAVE` / `TRANSFERRED` shortcuts.
4. **Append-Only Triggers:** Never `DELETE`/`UPDATE` ledger tables.
5. **Hydration:** Gate autofill / `fdprocessedid` with `mounted`.
6. **RAM Gate:** Bound JVM heaps; require ≥3 GB free before stack; Java LS can starve demos.
7. **Surgical Restarts:** `restart_service.ps1` from repo root; refresh service `classpath.txt` after logger changes.
8. **PowerShell:** Quote Maven `-D` flags; avoid `&&` chaining issues.
9. **Unit tests under auth ON:** Force `campx.internal.auth.enabled=false` in `@Before`.
10. **Role cache vs subscription gate:** Cache hits must re-check `subscriptionAllowsAccess` after PENDING/ACTIVE flips.
