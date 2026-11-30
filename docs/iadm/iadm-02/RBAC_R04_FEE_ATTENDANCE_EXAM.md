# RBAC Matrix v3.0 — R04 College Admin postures (fee / attendance / examination)

**Source:** `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md`  
**Role:** R04 — College Admin  
**Rule:** Quote only; do not invent. **NOT FOUND** where the matrix has no R04 cell.  
**Date:** 2026-11-30

### Vocabulary quoted from §4 (for reading the cells)

| Code | Permission | Meaning |
|---|---|---|
| V | View | Read permitted data |
| M | Manage | Composite administer / configure within service (ownership tables) |
| W | Write | Create / update operational data |
| — | None | No direct access |

---

## (a) Fee or finance settings

### Matrix section: §11.4 Finance — FIN-01…FIN-10

Quoted header and College Admin (R04) column cells:

| Microservice | Finance Manager | Accountant | Principal | College Admin (v2) | HOD | Student | Parent |
|---|---|---|---|---|---|---|---|
| FIN-01 Fee Structure | M | W | A | V | V | V | V |
| FIN-02 Fee Collection | M | W/X | V | V | — | X/V | X/V |
| FIN-03 Expense Management | M | W | A | V (not W/M) | W | — | — |
| FIN-04 Tax Management | M | W | A | — | — | — | — |
| FIN-05 Scholarship Management | A | W | A | V / W only if delegated | RV | W | V |
| FIN-06 Payroll | M | W/X | A | — | — | — | — |
| FIN-07 Finance Reports | M/E | E | E | E scoped | V | V | V |
| FIN-08 Audit & Compliance | M | W | V | V | — | — | — |
| FIN-09 Budget Management | M | W | A | V | RV | — | — |
| FIN-10 Financial Analytics | M/E | E | E | E scoped | V | V | — |

Quoted note under the same section:

> **v2.2 (owner decision):** College Admin (R04) removed from Tax (FIN-04) and Payroll (FIN-06). **SoD (adopted):** the creator of an expense, scholarship award or payroll run is not its approver; fee-structure author (FIN-01) ≠ approver; reconciliation / audit (FIN-08) ≠ payment execution.

### Related ceiling row — §10 R03 / R04 ceiling — what must leave (design target)

| Removed from | Example access that must leave | Likely new owner (confirm per key) |
|---|---|---|
| R04 | ACD-01…10 **M**, EXM manage, FIN manage, HRM manage, LMS admin | Same functional roles; Principal / HOD / CoE / Finance Manager / HR Manager |

### R04 posture (fee / finance)

| Row | Quoted College Admin (v2) cell | Posture |
|---|---|---|
| FIN-01 Fee Structure | `V` | **View only** |
| FIN-02 Fee Collection | `V` | **View only** |
| FIN-03 Expense Management | `V (not W/M)` | **View only** |
| FIN-04 Tax Management | `—` | **None** (not view, not manage) |
| FIN-05 Scholarship Management | `V / W only if delegated` | **View only**, or **write only when delegated** (matrix does not say Manage / M for R04 here) |
| FIN-06 Payroll | `—` | **None** |
| FIN-07 Finance Reports | `E scoped` | Export scoped (not Manage) |
| FIN-08 Audit & Compliance | `V` | **View only** |
| FIN-09 Budget Management | `V` | **View only** |
| FIN-10 Financial Analytics | `E scoped` | Export scoped (not Manage) |

Fee-structure / fee-collection posture for R04: **view only**. Scholarship is the only FIN row that allows more than view, and only as **W only if delegated** (not Manage).

---

## (b) Attendance configuration

### Matrix section: §11.1 Academic — ACD-01…ACD-10

Quoted attendance row (College Admin column = R04 v2 target):

| Microservice | Principal | HOD | Coordinator | Faculty | Student | College Admin (v2 target) | Domain admin (R07 Dean / R05 Principal) |
|---|---|---|---|---|---|---|---|
| ACD-08 Attendance Management | V | RV | W | W | V | V | R07 Dean / R05 Principal |

### Matrix section: §11.5 HRM — HRM-01…HRM-09

Quoted staff attendance row:

| Microservice | HR Manager | HR Officer | Principal | HOD | Employee/Faculty | College Admin (v2) |
|---|---|---|---|---|---|---|
| HRM-03 Attendance & Timesheet | M | W | V | RV | W | V |

### Related §11 intro rule (applies to ACD / FIN / HRM columns that once showed College Admin = M)

> **v2 rule:** where a column shows **College Admin = M** on ACD/LMS/FIN/HRM/CAM as if CADM owned the module, treat that as **legacy to be narrowed** — operational view (V) or delegated workflow only, after coverage map. Module **M** belongs to the domain admin roles named in §7.

### Related ceiling row — §10

| Removed from | Example access that must leave | Likely new owner (confirm per key) |
|---|---|---|
| R04 | ACD-01…10 **M**, EXM manage, FIN manage, HRM manage, LMS admin | Same functional roles; Principal / HOD / CoE / Finance Manager / HR Manager |

### R04 posture (attendance)

| Row | Quoted College Admin cell | Posture |
|---|---|---|
| ACD-08 Attendance Management | `V` | **View only** |
| HRM-03 Attendance & Timesheet | `V` | **View only** |

A separate matrix row titled “attendance configuration” (CFG / settings only): **NOT FOUND**. The attendance postures above are the R04 cells the matrix gives for attendance services.

---

## (c) Examination configuration

### Matrix section: §11.3 Examination — EXM-01…EXM-09

Quoted table as printed (no College Admin / R04 column):

| Microservice | Exam Controller | Exam Cell | Faculty | Valuator | HOD | Student | Principal |
|---|---|---|---|---|---|---|---|
| EXM-01 Student Exam Registration | M | W | V | — | RV | W | V |
| EXM-02 Exam Scheduling | A | W | V | V | V | V | A |
| EXM-03 Hall Ticket | A | W/P | V | — | V | V | V |
| EXM-04 Valuation Management | M | W | — | X/W | RV | — | — |
| EXM-05 Marks Approval | A | RV | W | W | RV | — | V |
| EXM-06 Mark Cards | A | W/P | V | — | V | V | V |
| EXM-07 Script Valuation | M | W | — | X/W | RV | — | — |
| EXM-08 Results Management | A | W/P | V | — | RV | V | A |
| EXM-09 Examination Reporting | M/E | E | E | V | E | V | E |

Quoted notes under the same section:

> SoD: Valuator ≠ Marks Approver ≠ Result Publisher.  
> **v2:** Examination timetables stay in EXM — not CADM-09.  
> **v2.1:** EXM-08 now shows Exam Cell **P** (publish after Controller **A**) so the “Result Publisher” in the SoD rule is an explicit role, matching EXM-03 and EXM-06.

**R04 / College Admin column in §11.3:** **NOT FOUND**.

### Related ownership — §7 Master microservice ownership matrix (v2)

Quoted header and Examination row:

| Service group | Domain | Primary administrative roles | Operational roles |
|---|---|---|---|
| EXM-01…09 | Examination | R12 Controller of Examinations | Exam Cell / Valuator / HOD / Faculty / Student |

### Related ceiling — §10

| Removed from | Example access that must leave | Likely new owner (confirm per key) |
|---|---|---|
| R04 | ACD-01…10 **M**, EXM manage, FIN manage, HRM manage, LMS admin | Same functional roles; Principal / HOD / CoE / Finance Manager / HR Manager |

### Related governing decision — §2

| ID | Decision | Matrix impact |
|---|---|---|
| CADM-D3 | Narrow R04 to CADM boundary | R04 loses Academic/Exam/Finance/HR **M** |

### Related CADM note that exam timetable is not CADM — §9 CADM-09 row

| Service | R04 | R05 Principal | R08 HOD | R31 Registrar | R03 | Notes |
|---|---|---|---|---|---|---|
| CADM-09 Timetable Management | M | A/V | V/W dept | V | — | Existing :8087; exam TT stays EXM |

### R04 posture (examination)

| Finding | Posture |
|---|---|
| Letter cell for R04 on EXM-01…EXM-09 | **NOT FOUND** (no College Admin column in §11.3) |
| §10 / CADM-D3 on EXM manage / Exam **M** | R04 must **not** hold Manage on examination |
| Separate row “examination configuration” for R04 | **NOT FOUND** |

Therefore the matrix does **not** assign R04 Manage, nor “manage only when delegated”, on examination services. It removes EXM **manage** from R04. It does **not** print a View (V) cell for R04 on EXM either.

---

## Optional adjacent configuration row (not fee / attendance / exam domain)

### Matrix section: §9 CADM services × college roles — CADM-01

| Service | R04 | R05 Principal | R08 HOD | R31 Registrar | R03 | Notes |
|---|---|---|---|---|---|---|
| CADM-01 College Profile & Configuration | M (delegated only) | V | — | V | V | Fail closed if delegation missing |

R04 posture on CADM-01 College Profile & Configuration: **manage only when delegated**.

### Matrix section: §8 IADM-02

| Service | R01 | R02 | R03 | R04 | R28 Auditor | Notes |
|---|---|---|---|---|---|---|
| IADM-02 Platform Configuration & Policy | M | M | W within allowed institute settings | V effective only | V | R04 cannot override IADM values |

R04 posture on IADM-02 platform configuration: **view only** (effective values only).

---

*End. Stop.*
