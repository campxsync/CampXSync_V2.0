# Cursor Handover — Start Here
**Document:** `docs/handover/CURSOR_START_HERE.md`  
**Target Environment:** Development Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`), Local Windows Host  
**Governing Branch:** `feature/java-backend-integration`  
**Last current-state refresh:** 2026-11-30 (CADM-01 S2 save pack Demo-verified 15/15; local commits pending owner review; not pushed)

---

## What to do next

1. Review CADM-01 S2 close-out (`docs/cadm/cadm-01/CLOSE_OUT_REPORT.md`) and headed evidence (`evidence/DEMO_S2.md` **15/15**).
2. Reply `APPROVED CADM-01` or `APPROVED CADM-01 COMMIT` / `CHANGES CADM-01: …` — push **not** authorized unless you say so.
3. Open items: FORCE RLS on `core.colleges` still **false**; IADM effective-config 403 for R04 (compose fallback); US-020 **DEFERRED**; US-019 DEFAULT validators.

Do **not** use `docs/archive/` for status, approvals or instructions.

---

## 1. Current State in 10 Bullets (context)

1. **Branch:** `feature/java-backend-integration` — CADM-01 S2 save pack implemented; not pushed.
2. **CADM-01:** live `HttpIadm02DelegationLookup` + profile save (website/email/phone); S06 Stitch 5 outcomes; headed **15/15** `DEMO_S2.md`.
3. **IADM-02:** consumer lookup elevates after verified headers (RLS fix so R04 can see grants); US-042 renew still partially completed.
4. **CSV:** US-018/021–033 Demo-verified; US-019 Screen-ready; US-020 DEFERRED; US-007 API-ready (compose fallback).
5. **FORCE RLS** on `core.colleges`: still **false** — no DDL applied; app + prior DB proof refuse cross-college writes.
6. **Stitch S06:** under `docs/design/stitch/cadm-01/s06_*` + `S06_INDEX.md`.
7. **Dev DB only:** `azulbaxszsqxymqmlwfe`.
8. **IADM-02 delegation** owner-approved earlier; CADM bound to real contract this session.
9. **IADM-03** earlier APPROVED COMMIT locally (`086f3c8`); not pushed.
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
