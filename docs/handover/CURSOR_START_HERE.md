# Cursor Handover — Start Here
**Document:** `docs/handover/CURSOR_START_HERE.md`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`), Local Windows Host  
**Governing Branch:** `feature/java-backend-integration`  
**Last current-state refresh:** 2026-11-30 (owner `APPROVED IADM-02-DELEGATION`; docs evidence commit local; Stitch skipped; CADM-01 not started; not pushed)

---

## What to do next

1. IADM-02 college-setting delegation **APPROVED** — evidence committed locally; push **not** authorized.
2. Do **not** start CADM-01 until separately authorized (adapter still `UnavailableDelegationLookup`).
3. Stitch pack for delegation remains **skipped**.

Do **not** use `docs/archive/` for status, approvals or instructions.

---

## 1. Current State in 10 Bullets (context)

1. **Branch:** `feature/java-backend-integration` — IADM-02 delegation addendum built; review proofs **13/13**; await approval; not pushed.
2. **IADM-02 delegation:** `:8100` `/api/v1/iadm/02`; desks `/platform|institution/configuration/delegations`; US-042 **partially completed** (renew filmed).
3. **Review evidence:** unit **20/20**; headed **8/8**; locked-key + cross-institute + stub deny in `evidence/REVIEW_PROOF.md`.
4. **CADM stub:** still `UnavailableDelegationLookup` (deny-by-default) until CADM-01 authorized separately.
5. **CADM-01:** read pack APPROVED COMMIT `f4b8b86`; S2 HOLD; S06 NO DESIGN FOUND.
6. **Stitch** for delegation: skipped this session.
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
