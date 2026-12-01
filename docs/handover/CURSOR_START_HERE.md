# Cursor Handover — Start Here
**Document:** `docs/handover/CURSOR_START_HERE.md`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`), Local Windows Host  
**Governing Branch:** `feature/java-backend-integration`  
**Last current-state refresh:** 2026-12-01 (CADM-02 through US-009 Partial; DDL approve pending; local commits; not pushed)

---

## What to do next

1. **DDL gate:** approve apply of `database/migrations/20261201163000_cadm02_foundation_keys.sql` on DEV (or continue US-010 with Java keys only).
2. Then CADM-02 **US-010** profile storage / RLS / version (or US-011 handover gate).
3. Shell `/college/users*`; service `:8108`. Push **not** authorized unless you say so.

Do **not** use `docs/archive/` for status, approvals or instructions.

---

## 1. Current State in 10 Bullets (context)

1. **Branch:** `feature/java-backend-integration` — CADM-02 S1 complete locally; not pushed.
2. **CADM-02 S0–S1:** US-001…005 design pack delivered; US-006 shell **partial** (routes + BFF; screenshots later).
3. **Stitch:** project `7813714091171467349` — S01–S08 + Panel 8 DERIVED states.
4. **CADM-02 Auth:** invite/create supported; resend/deactivate/session revoke **NOT SUPPORTED** in verified adapters.
5. **CADM-03:** **NOT FOUND** — role assignment Held (US-040…042); S06 shows exact unavailable copy.
6. **CADM-01:** S2 save pack + CHANGES evidence still local; headed **15/15** `DEMO_S2.md`.
7. **FORCE RLS** on `core.colleges`: still **false**.
8. **Dev DB only:** `azulbaxszsqxymqmlwfe`.
9. **Personas:** R08 HOD login missing; R05 email mismatch noted in Step 0.
10. **Next:** owner DDL approve for cadm02 keys, then US-010 (or continue US-010 Java-first).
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
