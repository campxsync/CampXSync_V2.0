# CADM-07 — Remediation & Investigation Notes Domain Contracts (Proposal)

**Status:** Formal domain contracts drafted from owner decisions — **not implemented**  
**Domains:** US-035 Remediation Tracking · US-036 Investigation Notes  

---

## 1. Remediation contract (US-035)

### 1.1 Ownership

| Concern | Owner |
|---|---|
| Workflow & metadata | CADM-07 |
| Control definition | IADM-07 (reference only) |
| Evidence bytes | Storage service |
| Audit trail | Shared Audit |

### 1.2 Lifecycle (owner-approved)

```
Open → Assigned → In Progress → Submitted for Review → Closed
```

Additional authorised outcomes:

- **Returned for Correction** (from Submitted for Review → In Progress or Assigned — **exact target Owner confirm**)  
- **Reopened** (from Closed → Open/Assigned — where authorised)

### 1.3 Valid transitions (proposed enforcement table)

| From | To | Who may act | Notes |
|---|---|---|---|
| — | Open | R04 / R31 create; reviewer may **recommend** open | Must reference control (+ evidence when applicable) |
| Open | Assigned | R04 / R31 with assign permission | Assignee same college |
| Assigned | In Progress | Assignee or authorised operator | |
| In Progress | Submitted for Review | Assignee | |
| Submitted for Review | Closed | Authorised reviewer/approver | Verify correction first |
| Submitted for Review | Returned for Correction | Authorised reviewer | Reason required |
| Closed | Reopened | Authorised role only | Preserve history |
| * | * illegal | Anyone else | Fail closed |

### 1.4 Separation of duties

- Assignee **cannot** close own work.  
- Creator **cannot** automatically approve closure.  
- No invented compliance scores or auto-deadlines.  
- Due dates only from explicit assignment or authoritative published rule.

### 1.5 Historical preservation

- Preserve `control_ref` + `control_version`.  
- Control withdrawal must not delete remediation rows.  
- Full transition history retained (`remediation_transition`).

### 1.6 Audit events (proposed action names — catalogue approval required)

Examples for Shared Audit (names **Proposed** until audit catalogue owner confirms):  
`CADM07_REMEDIATION_CREATED`, `_ASSIGNED`, `_STATUS_CHANGED`, `_CLOSED`, `_REOPENED`.

Fail closed if required audit write unavailable.

### 1.7 Concurrency / failure

- Optimistic `row_version` on remediation header.  
- Reject stale transitions.  
- Partial updates must not leave illegal status without history row.

---

## 2. Investigation notes contract (US-036)

### 2.1 Ownership

Separate confidential CADM-07 domain; **never** mutates Shared Audit events.

### 2.2 Association

- `investigation_ref` required.  
- Optional `control_ref`.  
- Multiple authorised participants may add notes.

### 2.3 Permissions / visibility

| Actor | Create | View |
|---|---|---|
| R04 / R31 | College-wide | College-wide |
| Designated reviewer | Assigned investigations | Assigned |
| R10 Faculty | Assigned investigations only | Assigned |
| R08 HOD | **No default** | **No default** |
| Others | None | None |

### 2.4 Edit / correction / delete

| Rule | Behaviour |
|---|---|
| Author edit | Allowed only before formal review/closure |
| After closure/review | Immutable |
| Corrections | New note row with `supersedes_note_id`; original retained |
| Permanent delete | **Forbidden** |
| Attachments | **None** initially — evidence via US-033 |
| Edit others’ notes | Forbidden |
| Messaging / threads | Out of scope |

### 2.5 Confidentiality / export

- College isolation only; no cross-college.  
- No export/download by default.  

### 2.6 Retention / legal hold

See `RETENTION_LIFECYCLE_DESIGN.md` — duration OWNER-OPEN; holds block purge.

### 2.7 Audit

Note create/correct audited via Shared Audit; fail closed when required.

---

## 3. Classification

| Item | Label |
|---|---|
| Lifecycle / SoD / notes rules | **Proposed design** aligned to owner decisions |
| Schema / APIs / keys | **Implementation not authorised** |
| Transition edge cases (Returned target state) | **Owner decision required** (minor) |
