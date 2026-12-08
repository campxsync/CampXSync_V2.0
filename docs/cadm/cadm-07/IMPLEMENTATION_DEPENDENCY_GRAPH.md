# CADM-07 — Implementation Dependency Graph

**Date:** 2026-12-07  
**Rule:** A proposal document alone does **not** make a story IMPLEMENTATION READY.  

---

## 1. Dependency graph (textual)

```
Shared Audit college READ (A) ─────────────┬──► US-031
                                           └──► US-028 (event reference lookup)
                                                │
CADM-07 metadata schema approved (D) ───────────┼──► US-028, US-033, US-034, US-035, US-036
                                                │
Retention durations + enforcer named (F) ───────┼──► US-028, US-036 (+ evidence file retention)
                                                │
IADM-07 college control READ (B) ───────────────┴──► US-032

STM-06 formal binding + upload/download contract (C) ──► US-033 ──► US-034
         │                                              │
         └── ZIP capability (C) ────────────────────────┴──► US-037

CADM-03 / IAM keys + assignments (E) ──► US-028 grants, US-031/032 effective grants,
                                         US-033–037 proposed keys, reviewer/approver SoD

Remediation domain contract (G) ──► US-035
Notes domain contract (G) ───────► US-036

R05 Principal history confirm ──► US-028 (already decided: excluded by default)
```

---

## 2. Story-by-story readiness (post dependency wave)

| Story | Required foundations | Still missing after this wave | Readiness |
|---|---|---|---|
| US-028 | Schema D; Audit lookup A; IAM history grants E; Retention F; R05 excluded | Published audit lookup; approved DDL; retention duration/enforcer; grant realignment for R10 | **BLOCKED** |
| US-031 | Audit READ A; IAM search effective R04/R31 | Published college READ contract | **BLOCKED** |
| US-032 | IADM-07 READ B; IAM checklist R04/R31 | Published college applicability contract | **BLOCKED** |
| US-033 | STM-06 binding C; Schema D; IAM submit E | Formal binding; allowlist/size; orphan protocol; keys; DDL | **BLOCKED** |
| US-034 | US-033 + IAM review/approve assignments E; Schema D | All US-033 blockers + assignment model approval | **BLOCKED** |
| US-035 | Schema D; Contract G; IAM remediation E | DDL; keys; minor Returned-target confirm | **BLOCKED** |
| US-036 | Schema D; Contract G; IAM notes E; Retention F | DDL; keys; duration | **BLOCKED** |
| US-037 | US-033 + ZIP C; IAM download/export E; HOD dept source | ZIP not in STM-06; binding; keys | **BLOCKED** |

**Aggregate: 0 / 8 IMPLEMENTATION READY.**

---

## 3. Ready criteria checklist (reminder)

A story becomes IMPLEMENTATION READY only when all are true:

- [ ] External contracts **published or formally approved** (not merely proposed)  
- [ ] Data ownership + schema design **approved**  
- [ ] IAM permissions + assignment models **approved**  
- [ ] Retention resolved where relevant  
- [ ] Required storage capabilities **exist**  
- [ ] Security/scope enforcement demonstrable  

---

## 4. Next gate

After owner/service approvals land in-repo, re-run `HELD_IMPLEMENTATION_GATE_REPORT.md` style source verification before any HELD coding.
