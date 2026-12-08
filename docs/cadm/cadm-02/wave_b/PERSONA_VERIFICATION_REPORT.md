# CADM-02 Wave B — Persona Verification Report

**Date:** 2026-12-02  
**Baseline commit:** `a275701`  
**Mode:** Verification using Wave A evidence + Wave B blockers; R08 not re-seeded

---

## Summary

| Persona | Wave B status | Evidence |
|---|---|---|
| R04 College Admin | Regression via US-026 headed **PASS** | `evidence/wave_b/us026/` |
| R05 Principal | **Verified** in Wave A (not re-run; no regression trigger) | `evidence/wave_a/r05/DEMO.md` **6/6** |
| R08 HOD | **BLOCKED** — Academic Modules contract NOT FOUND; seed forbidden | `wave_b/ACADEMIC_MODULES_DEPARTMENT_SCOPE_FINDINGS.md` |
| R31 Registrar | Wave A manage refuse + matrix | `us026/DEMO_WAVE_A.md`, `Cadm02PersonaMatrixTest` |
| R03 Institution Admin | Wave B ceiling film **PASS** | `wave_b/us026/04_r03_ceiling_refused.png` |
| R28 Auditor | Unit matrix deny (no desk) | `Cadm02PersonaMatrixTest` |

---

## Matrix cells (CADM-02 view)

Expected from `Cadm02PersonaMatrixTest` / permission matrix (permission keys, not role-name inference):

| Actor | list | details | create | edit | deactivate | reactivate | history |
|---|---|---|---|---|---|---|---|
| R04 | allow | allow | allow | allow | allow | allow | allow |
| R05 | allow | allow | deny | deny | deny | deny | deny |
| R08 | allow* | allow* | deny | deny | deny | deny | deny |
| R31 | allow | allow | deny | deny | deny | deny | deny |
| R03 | deny | deny | deny | deny | deny | deny | deny |
| R28 | deny | deny | deny | deny | deny | deny | deny |

\*R08 allow is **department-limited**; without authoritative scope + seed, live headed cells remain open.

---

## R05 (Wave A — retained)

| Check | Result |
|---|---|
| Overview /users reachable | PASS |
| Invite nav hidden | PASS |
| History nav hidden | PASS |
| List reachable | PASS |
| Manage invite refused | PASS |
| Other college desks forbidden | PASS |

Distinct UI bucket `principal` (not folded to `college_admin`). BFF view-only allow-list. Manage still R04-only at BFF + Java `iam.has_permission`.

**Wave B:** no code change; not re-filmed.

---

## R08 (Workstreams A/B)

| Check | Result |
|---|---|
| Authoritative department-scope contract | **NOT FOUND** |
| Seed R08 with invented assignment | **STOPPED** |
| In-dept allow / out-of-dept deny headed | **NOT VERIFIED** |
| Tenant isolation headed | **NOT VERIFIED** |
| Backend limited-view code against interim IAM | Present; labelled interim |
| BFF / UI role readiness | **Blocked separately** — HOD folds to `faculty` in `resolve-role.ts`; `CADM02_VIEW_ROLES` omits HOD (`route.ts`) |

Affected stories remain PARTIAL for R08 cells: US-009, US-015, US-018, US-019, US-031, US-035, US-037.

**Wave C prerequisite (after D-02):** distinct `hod` UI bucket (mirror Wave A `principal`) + BFF view allow-list — do not treat IAM seed alone as sufficient.

---

## R04 / R31 / R03 Wave B notes

- R04 peer-admin + other-college + self guardrails filmed (`US026_GUARDRAIL_EVIDENCE.md`).
- R03 access-denied confirmed again.
- R31: Wave A film retained; unit matrix deny for manage.

---

## Automated persona slice (Wave B)

```text
mvn test -pl services/administration-services/cadm-02-user-management-service
  -Dtest=AccountActionGuardrailsTest,Cadm02SupabaseAuthAdapterTest,Cadm02PersonaMatrixTest,Cadm02ReadOnlyAccessTest
```

**Tests run: 16, Failures: 0, Errors: 0, Skipped: 0**

---

## Owner actions to close remaining persona cells

1. Decide D-02 (Academic Modules vs interim IAM scope).  
2. Authorize D-04 synthetic R08 seed using the chosen contract.  
3. Re-run headed R08 overview/list/detail/mask/out-of-dept deny + US-035/037 checklist cells.
