# Cursor Handover — Start Here
**Document:** `docs/handover/CURSOR_START_HERE.md`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`), Local Windows Host  
**Governing Branch:** `feature/java-backend-integration`  
**Last current-state refresh:** 2026-12-01 (CADM-02 US-001 Step 0 delivered; continue S1 Stitch; local commits; not pushed)

---

## What to do next

1. Continue CADM-02 execution: **US-002** Stitch inventory → **US-003…005** designs → **US-006** shell (design-first; no frontend before Stitch pack).
2. Step 0 evidence: `docs/cadm/cadm-02/STEP0_REPORT.md` — proposed port **8108**, prefix `/api/v1/cadm/02`.
3. CADM-01 remains awaiting `APPROVED CADM-01` / COMMIT separately; push **not** authorized unless you say so.

Do **not** use `docs/archive/` for status, approvals or instructions.

---

## 1. Current State in 10 Bullets (context)

1. **Branch:** `feature/java-backend-integration` — CADM-02 kickoff; not pushed.
2. **CADM-02 US-001:** Step 0 complete — legacy `/college-admin/users` is in-memory; handover = `plat.college_cadm_handovers.status=COMPLETED`.
3. **CADM-02 Auth:** invite/create supported via existing IADM Auth Admin pattern; resend/deactivate/session revoke **NOT SUPPORTED** in verified adapters.
4. **CADM-03:** **NOT FOUND** — role assignment Held (US-040…042).
5. **CADM-01:** S2 save pack + CHANGES evidence still local; headed **15/15** `DEMO_S2.md`.
6. **FORCE RLS** on `core.colleges`: still **false**.
7. **Dev DB only:** `azulbaxszsqxymqmlwfe`.
8. **Personas:** R08 HOD login missing; R05 email mismatch noted in Step 0.
9. **IADM-03** D-03 apply vs record-only remains owner-open.
10. **Next story:** CADM-02-US-002 design-system inventory.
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
