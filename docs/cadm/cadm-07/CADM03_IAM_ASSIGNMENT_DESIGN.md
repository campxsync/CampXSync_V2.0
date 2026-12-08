# CADM-07 — CADM-03 / IAM Assignment & Permission Design (Proposal)

**Status:** Mapping proposal for owner review — **no permission keys created or activated**  
**Owners:** IAM / CADM-03 Roles & Access (`:8109`)  
**Canonical roles:** R04 College Administrator · R05 Principal · R08 HOD · R10 Faculty · R31 Registrar  

---

## 1. Verified existing capabilities

| Capability | Status | Evidence |
|---|---|---|
| CADM-03 assignment requests / history / delegations | **Verified existing** | `cadm03.assignment_requests`, `PostgresCadm03Repository`, `Cadm03MutationService` |
| Delegation with validity / revoke | **Verified existing** | Delegation create/revoke paths in CADM-03 |
| IAM permission catalogue + `iam.has_permission` | **Verified existing** | Used by CADM services via `UserSecurityContext` |
| Additive CADM-07 keys (read-only V1) | **Verified existing** | `20261207120000_cadm07_foundation_keys.sql`; `Cadm07PermissionMatrix` |
| “Assigned reviewer” as canonical role | **Forbidden / not a role** | RBAC Matrix V3.0 — delegation on existing roles |
| CADM-07 submit/review/approve/export keys | **NOT FOUND** | Only five read keys |

---

## 2. Reuse vs extension

| Need | Reuse | Extension required |
|---|---|---|
| College-scoped role assignment | CADM-03 workflows | Possibly new **assignment purpose codes** for compliance reviewer/approver — **Owner decision** |
| Time-boxed delegation | CADM-03 delegations | Map to evidence review / remediation recommend |
| Permission checks | `iam.has_permission` | New `cadm07.*` keys **only after owner approves names** |
| Department scope for HOD export | CADM-04 HOD department contract (exists for timetable) | Confirm same trusted dept source for CADM-07 US-037 |

---

## 3. Permission mapping proposal (names for owner review only)

> **Label:** Proposed design — **Owner decision required**. Do **not** insert into `iam.permissions` until approved.

| Behaviour | Proposed key (proposal) | Suggested grant target |
|---|---|---|
| Desk / overview | `cadm07.view` | **Existing** — R04, R05, R08, R31 (V1); feature gates narrow further |
| Audit search (US-031) | `cadm07.search` | **Existing** — grant effective use to **R04, R31 only** (deny R05/R08/R10 in service even if template historically wider) |
| Checklist (US-032) | `cadm07.checklist.view` | **Existing** — effective **R04, R31 only** |
| History college-wide (US-028) | `cadm07.history.view-all` | **Existing** — **R04, R31** |
| History own (US-028) | `cadm07.history.view-own` | **Existing** — **R10, R08**; **not R05** by default |
| Evidence submit | `cadm07.evidence.submit` (**proposed**) | R04, R31 |
| Evidence review | `cadm07.evidence.review` (**proposed**) | Via **assignment** on R04/R31/R10 |
| Evidence approve | `cadm07.evidence.approve` (**proposed**) | Via **assignment** — separate from review |
| Evidence download | `cadm07.evidence.download` (**proposed**) | Explicit grant; view ≠ download |
| Evidence export ZIP | `cadm07.evidence.export` (**proposed**) | Explicit grant; HOD dept-scoped |
| Remediation create | `cadm07.remediation.create` (**proposed**) | R04, R31 |
| Remediation assign | `cadm07.remediation.assign` (**proposed**) | R04, R31 (separate) |
| Remediation close | `cadm07.remediation.close` (**proposed**) | Assigned approver/reviewer authority |
| Notes create/view | `cadm07.notes.write` / `cadm07.notes.read` (**proposed**) | R04/R31 college; others assignment-scoped |

**Principal (R05):** retains `cadm07.view` for desk entry if allowlisted; **no** US-028 history, **no** US-031/032 feature access, **no** default submit/review unless future owner decision.

**Faculty (R10):** no desk in constrained V1 matrix denial list historically — owner decisions now require assignment-based review/notes/download → **IAM GAP** until R10 grants + assignment model approved.

---

## 4. Assignment model (proposed)

| Attribute | Rule |
|---|---|
| Assignment target | Existing user holding an existing canonical role (R04/R10/R31/…) |
| Scope | College required; department when HOD/export |
| Assigning authority | R04/R31 or CADM-03-authorised delegator — **Owner confirm** |
| Effective period | `valid_from` / `valid_to` (reuse CADM-03 delegation pattern) |
| Revocation | Immediate; blocks subsequent review/download |
| Review vs approve | Separate assignments / keys |
| SoD | Submitter ≠ reviewer ≠ approver for same submission; assignee ≠ closer |

Server resolves trusted college (and department via approved CADM-04/IAM source). Client headers never authorise.

---

## 5. Feature ↔ permission quick map

| Story | Keys / assignments |
|---|---|
| US-028 | `history.view-all` / `history.view-own` (existing) + grant realignment |
| US-031 | `search` effective R04/R31 |
| US-032 | `checklist.view` effective R04/R31 |
| US-033 | proposed `evidence.submit` |
| US-034 | proposed review/approve + assignments |
| US-035 | proposed remediation.* + assignments |
| US-036 | proposed notes.* + assignments |
| US-037 | proposed download/export + HOD dept |

---

## 6. Classification

| Item | Label |
|---|---|
| CADM-03 assignment/delegation | **Verified existing** |
| Proposed new keys | **Proposed design** · **Owner decision required** |
| Key creation / activation | **Implementation not authorised** |
| New canonical roles | **Forbidden** |
