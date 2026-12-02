# Cursor Handover — Start Here
**Document:** `docs/handover/CURSOR_START_HERE.md`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`), Local Windows Host  
**Governing Branch:** `feature/java-backend-integration`  
**Last current-state refresh:** 2026-12-02 (CADM-03 S2/S3/S4 — B3 allowlist + shared IAM; S4 partial on live IAM cycle; not pushed)

---

## What to do next

1. **CADM-03 owner approval** for this S2/S3/S4 slice (`APPROVED CADM-03-S4` or changes). Optional headed apply→revoke on DEV when a subject user id is chosen.
2. Delegation **US-034…038** stays **HOLD B1** until owner confirms issuer.
3. CADM-02 Final Seven / Academic Modules contract remains blocked separately (`docs/cadm/cadm-02/final_seven/ACADEMIC_MODULES_CONTRACT_ESCALATION.md`). Push **not** authorized unless you say so.

Do **not** use `docs/archive/` for status, approvals or instructions.

---

## 1. Current State in 10 Bullets (context)

1. **Branch:** `feature/java-backend-integration` — CADM-03 S0/S1 local; **not pushed**.
2. **CADM-03:** service `:8109` `/api/v1/cadm/03`; schema `cadm03` FORCE RLS; additive `cadm03.*` keys hash-proved.
3. **CADM-03:** B3 allowlist live; S2/S3 mutations via `plat.cadm03_*`; S4 audit/review desks; live IAM read-back **pending** first assignment row on DEV.
4. **Stitch:** eight screens under `docs/design/stitch/cadm-03/` (project `1979142168471990840`).
5. **S1 headed:** `evidence/s1/DEMO.md` — **14/14 PASS** (R04/R05/R31 + R08/R03 refuse).
6. **CADM-02 counts (unchanged):** **31 COMPLETE / 7 PARTIAL / 3 HELD / 1 N/A**; Final Seven still blocked on Academic Modules.
7. **Allowlist:** nine R08–R39 codes via `CAMPX_CADM03_ALLOWLIST` + `cadm03.release_allowlist`.
8. **Delegation:** US-034…038 HOLD B1.
9. **Dev DB only:** `azulbaxszsqxymqmlwfe`.
10. **Next:** Owner slice approval; optional full apply→revoke demo + IADM-08 CADM03 search screenshot.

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
