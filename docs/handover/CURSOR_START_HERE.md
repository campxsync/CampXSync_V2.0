# Cursor Handover — Start Here
**Document:** `docs/handover/CURSOR_START_HERE.md`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`), Local Windows Host  
**Governing Branch:** `feature/java-backend-integration`  
**Last current-state refresh:** 2026-12-14 (HRM-07 Exit Management Service `:8121` — Gates `Step 0 -> G3 -> G4 -> G5 -> G6` Complete & DEV Verified; 16/16 HRM-07 Maven, 62/62 Gateway, 7/7 Headed Playwright, 13/13 FORCE RLS)

---

## What to do next

1. **HRM-01 (`:8115`) through HRM-07 (`:8121`)** are built and DEV-verified on `azulbaxszsqxymqmlwfe` on `feature/java-backend-integration` (local commits: `2eb2707b` G3, `f9f7d574` G4, `f3abdff8` G5, plus G6 close-out; not pushed).
2. HRM-07 reconciled counts (`47` stories): **`37` Completed**, **`1` Architecture-Constraint** (`US-042`), **`5` Partially Completed** (`US-010`, `US-019`, `US-026`, `US-029`, `US-047` — external `COMM-01` mailer & `CADM-02` outbox listener carry-overs), **`4` HELD** (`US-043`..`US-046`). Unconfirmed tenant policy placeholders (`OD-01`/`OD-02`/`OD-10`/`OD-14`/`DEATH_IN_SERVICE`) remain configurable via `PUT /api/v1/hrm/07/policies`.
3. Next HRM / Finance / Platform wave per owner prompt (e.g., `HRM-08` HR Analytics, `FIN-06` Payroll Execution, `COMM-01` Notification Service, or `CADM-02` outbox consumer).

Do **not** use `docs/archive/` for status, approvals or instructions.

---

## 1. Current State in 10 Bullets (context)

1. **Branch:** `feature/java-backend-integration` — HRM-01..HRM-07 (`:8115`–`:8121`) built & DEV-verified on `azulbaxszsqxymqmlwfe`; HRM-07 Gates G3–G6 complete (`16/16` Maven, `62/62` Gateway, `144/144` STM-06, `7/7` headed Playwright `1440x900`, `tsc --noEmit` 0, `RESTART_PROOF.json` PASS, `13/13` `hrm.exit_*` `FORCE RLS`).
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
