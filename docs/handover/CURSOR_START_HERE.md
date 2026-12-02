# Cursor Handover — Start Here
**Document:** `docs/handover/CURSOR_START_HERE.md`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`), Local Windows Host  
**Governing Branch:** `feature/java-backend-integration`  
**Last current-state refresh:** 2026-12-02 (CADM-03 CHANGES S4: B1 + plat lockdown + negatives; await APPROVED; not pushed)

---

## What to do next

1. **CADM-03 owner approval** for this slice (`APPROVED CADM-03-S4` or `CHANGES`).
2. Delegation **US-034…038** stays **HOLD B1** until Option A is confirmed in clear text.
3. Optional follow-up: wire IADM-08 persistence so `/platform/audit` lists `CADM03_*` (today `persistence=none`).
4. CADM-02 Final Seven remains blocked on Academic Modules. Push **not** authorized unless you say so.

Do **not** use `docs/archive/` for status, approvals or instructions.

---

## 1. Current State in 10 Bullets (context)

1. **Branch:** `feature/java-backend-integration` — CADM-03 S0–S4 local commits; **not pushed**.
2. **CADM-03:** `:8109` `/api/v1/cadm/03`; `cadm03` FORCE RLS; additive keys + schema grants for `authenticated`.
3. **Shared IAM:** `plat.cadm03_assign_role` / `revoke` on DEV; hash MATCH; live request `b77c549b-…` ACTIVE→REVOKED.
4. **B3 allowlist:** nine codes; R09/R10/R11 not FIN/HR; R33 inside R04 ceiling; none dropped.
5. **Evidence:** `docs/cadm/cadm-03/evidence/{s1,s2,s4,live}/` + `US027_SHARED_IAM.md`.
6. **CADM-02 counts (unchanged):** **31 COMPLETE / 7 PARTIAL / 3 HELD / 1 N/A**.
7. **Gap:** IADM-08 platform audit desk does not surface shared `CADM03_*` (`persistence=none`).
8. **Delegation:** US-034…038 HOLD B1.
9. **Dev DB only:** `azulbaxszsqxymqmlwfe`.
10. **Next:** Owner `APPROVED CADM-03-S4` / `CHANGES`; optional B1 confirmation.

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
