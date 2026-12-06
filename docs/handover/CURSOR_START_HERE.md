# Cursor Handover — Start Here
**Document:** `docs/handover/CURSOR_START_HERE.md`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`), Local Windows Host  
**Governing Branch:** `feature/java-backend-integration`  
**Last current-state refresh:** 2026-12-06 (F2 headed DEV proof 10/10 PASS — await owner approval)

---

## What to do next

1. Review F2 headed evidence: `docs/demos/F2-HOD-TIMETABLE-AUTH/DEMO.md` (+ report / RBAC reconciliation).
2. Choose next: `APPROVED F2`, `APPROVED F2 COMMIT`, or `CHANGES F2: …`.
3. See `docs/prompts/NEXT_TASK.md`.

Do **not** use `docs/archive/` for status, approvals or instructions.

---

## 1. Current State in 10 Bullets (context)

1. **Branch:** `feature/java-backend-integration` — up to date with origin; F2 changes **uncommitted**.
2. **F2:** CADM-04 owns HOD→dept contract; timetable consumes it; HOD CRUD dept-scoped (unit PASS).
3. **Contract:** `GET /api/v1/cadm/04/hod-department-scope` — fail closed missing/inactive/ambiguous.
4. **RBAC:** HOD already has `acd09.view|write|manage`; no seed invent — reconciliation doc PASS.
5. **G-R04-01:** Replacement desks owner-approved earlier; R04 write cutover applied in prior commits.
6. **CADM-02/06:** Still on legacy ACD-01 hod-department-scope (migrate later if owner wants).
7. **Dev DB only:** `azulbaxszsqxymqmlwfe`.
8. **No commit/push** for F2 without explicit owner phrase.
9. **Headed F2:** `docs/demos/F2-HOD-TIMETABLE-AUTH/` **10 PASS / 0 FAIL** (HOD desk + slot create + denies).
10. **Next:** `APPROVED F2` / `APPROVED F2 COMMIT`, or `CHANGES F2`.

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
