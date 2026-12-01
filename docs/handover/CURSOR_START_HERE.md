# Cursor Handover — Start Here
**Document:** `docs/handover/CURSOR_START_HERE.md`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`), Local Windows Host  
**Governing Branch:** `feature/java-backend-integration`  
**Last current-state refresh:** 2026-12-01 (CADM-02 Closure Wave A; counts 25/14/3; not pushed)

---

## What to do next

1. Owner review of `docs/cadm/cadm-02/CADM-02_CLOSURE_WAVE_A_REPORT.md`.
2. Wave B: R08 seed after D-02; optional live Auth ban; US-032 live revoke runbook.
3. US-040…042 remain **Held** until CADM-03 exists. Push **not** authorized unless you say so.

Do **not** use `docs/archive/` for status, approvals or instructions.

---

## 1. Current State in 10 Bullets (context)

1. **Branch:** `feature/java-backend-integration` — Closure Wave A local; **not pushed**; HEAD `e802623` + uncommitted Wave A work.
2. **CADM-02 counts:** **25 COMPLETE / 14 PARTIAL / 3 HELD** after Wave A (baseline was 14/25/3).
3. **R05:** distinct `principal` UI bucket; headed **6/6** `evidence/wave_a/r05`.
4. **Auth:** invite/create + deactivate/reactivate (`ban_duration`) supported; resend + session revoke **NOT_SUPPORTED**.
5. **CADM-03:** **NOT FOUND** — US-040…042 Held.
6. **Stitch runtime index:** `evidence/wave_a/stitch/STITCH_RUNTIME_COMPARISON_INDEX.md` (8/8).
7. **FORCE RLS** on `core.colleges`: still **false**.
8. **Dev DB only:** `azulbaxszsqxymqmlwfe`.
9. **Personas:** R08 still missing (Academic Modules contract NOT FOUND); R05 verified for CADM-02 view.
10. **Next:** Owner Wave A review; Wave B R08/live Auth/US-032.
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
