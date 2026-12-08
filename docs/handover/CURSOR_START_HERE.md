# Cursor Handover — Start Here
**Document:** `docs/handover/CURSOR_START_HERE.md`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`), Local Windows Host  
**Governing Branch:** `feature/java-backend-integration`  
**Last current-state refresh:** 2026-12-07 (CADM-07 final blocker closure — STM-06 evidence path live; await owner)

---

## What to do next

1. Review headed pack `docs/cadm/cadm-07/evidence/headed-live/` (RESULTS **19/0**) and runbook `docs/cadm/cadm-07/BROWSER_DEMO_RUNBOOK.md`.
2. Owner phrases: `APPROVED CADM-07` / `APPROVED CADM-07 COMMIT` / `CHANGES CADM-07: …`.
3. F2-CORRECTIVE remains uncommitted separately — see `docs/prompts/NEXT_TASK.md`.

Do **not** use `docs/archive/` for status, approvals or instructions.

---

## 1. Current State in 10 Bullets (context)

1. **Branch:** `feature/java-backend-integration` — CADM-07 held-wave + STM-06 binding **uncommitted**.
2. **CADM-07:** Service `:8113`, gateway `/api/v1/cadm/07`, desk `/college/audit-compliance`.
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
