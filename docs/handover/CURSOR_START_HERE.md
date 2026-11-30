# Cursor Handover — Start Here
**Document:** `docs/handover/CURSOR_START_HERE.md`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`), Local Windows Host  
**Governing Branch:** `feature/java-backend-integration`  
**Last current-state refresh:** 2026-11-30 (CADM-01 `APPROVED CADM-01 COMMIT` `f4b8b86`; S2 HOLD; not pushed)

---

## What to do next

1. **CADM-01** interim read-side close-out **APPROVED COMMIT** locally (`f4b8b86`). Push **not** authorized.
2. S2 saves remain **HOLD** until IADM college-delegation contract exists; S06 still **NO DESIGN FOUND**.
3. Do **not** invent CADM delegation. Await next-module authorization.

Do **not** use `docs/archive/` for status, approvals or instructions.

---

## 1. Current State in 10 Bullets (context)

1. **Branch:** `feature/java-backend-integration` — CADM-01 `APPROVED CADM-01 COMMIT` **`f4b8b86`**; not pushed.
2. **CADM-01:** `:8107` via gateway `:8080`; `/college/profile` read pack Demo-verified for R04/R31/R03/R05.
3. **R05 Auth:** `principal.campx@gmail.com` ↔ PRINCIPAL assignment on DEV_TEST_COLLEGE; creds in `.env.audit`.
4. **S2:** HOLD (no invented delegation); US-033 Partial (R05 done, save film blocked).
5. **S06:** NO DESIGN FOUND (Stitch timeout; not invented).
6. **Evidence:** `docs/cadm/cadm-01/evidence/DEMO.md`, `CLOSE_OUT_REPORT.md`.
7. **Dev DB only:** `azulbaxszsqxymqmlwfe`.
8. **IADM-03** earlier APPROVED COMMIT locally (`086f3c8`); not pushed.
9. **IADM-07** previously APPROVED COMMIT & pushed (`3e92222` / `788e31c`).
10. **D-03** (apply vs record-only) stays with the owner.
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
