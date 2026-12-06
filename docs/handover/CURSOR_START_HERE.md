# Cursor Handover — Start Here
**Document:** `docs/handover/CURSOR_START_HERE.md`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`), Local Windows Host  
**Governing Branch:** `feature/java-backend-integration`  
**Last current-state refresh:** 2026-12-06 (F2-CORRECTIVE approved; final evidence pack — await COMMIT phrase)

---

## What to do next

1. Review `docs/reports/F2_FINAL_EVIDENCE_FOR_COMMIT.md` (RBAC + fail-closed + isolation).
2. Commit only on `APPROVED F2-CORRECTIVE COMMIT` (no push unless asked).
3. See `docs/prompts/NEXT_TASK.md`.

Do **not** use `docs/archive/` for status, approvals or instructions.

---

## 1. Current State in 10 Bullets (context)

1. **Branch:** `feature/java-backend-integration` — baseline F2 commit `14a01f2a`; corrective delta **uncommitted**.
2. **F2 corrective:** HTTP 500 foreign-subject create fixed → typed **403** `ACD_TIMETABLE_HOD_DEPARTMENT_DENIED`.
3. **Dept-scope proof:** department + entries APIs (not BFF root-publish role gate).
4. **HOD CRUD:** own allow / other deny; list read-back + soft-delete DB verified.
5. **Contract:** CADM-04 `hod-department-scope` unchanged ownership.
6. **CADM-02/06:** Still on legacy ACD-01 scope host (residual).
7. **Dev DB only:** `azulbaxszsqxymqmlwfe`.
8. **No push** without explicit owner phrase.
9. **Headed corrective:** `docs/demos/F2-HOD-TIMETABLE-AUTH/` **13 PASS / 0 FAIL**.
10. **Next:** `APPROVED F2-CORRECTIVE` / `… COMMIT`, or `CHANGES F2-CORRECTIVE`.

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
