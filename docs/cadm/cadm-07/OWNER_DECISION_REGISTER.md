# CADM-07 — Owner Decision Register

**Date:** 2026-12-07 (RBAC role-name correction same day)  
**Branch:** `feature/java-backend-integration`  
**Mode:** Documentation only — **not** implementation authorisation  
**Dev DB:** `azulbaxszsqxymqmlwfe` (no writes performed by this task)  
**Canonical roles:** Enterprise RBAC Matrix V3.0  
**Sources:** Owner decisions consolidation (2026-12-07) + owner RBAC role-name correction (2026-12-07)

---

## 1. Scope of this register

Records **approved business decisions** for the eight previously HELD stories:

| ID | Human-readable name |
|---|---|
| US-028 | Compliance Activity History |
| US-031 | College Audit Event Search and Detail |
| US-032 | Published Control Checklist |
| US-033 | Evidence Submission |
| US-034 | Evidence Review and Separation of Duties |
| US-035 | Remediation Tracking |
| US-036 | Investigation Notes |
| US-037 | Evidence Download and Export |

Owner approval here covers **business decisions only**. It does **not** authorise implementation, migrations, new permission keys, schemas, or service-contract invention.

---

## 2. Canonical role mapping (RBAC Matrix V3.0) — RESOLVED

Verified against Enterprise RBAC Matrix V3.0. **Do not interchange Principal and Faculty.**

| Role code | Canonical role name |
|---|---|
| R04 | College Administrator |
| R05 | Principal |
| R08 | Head of Department (HOD) |
| R10 | Faculty |
| R31 | Registrar |

**Correction note:** An earlier draft of the owner-decision pack mislabeled R05 as Faculty. That error is **closed**. Faculty behaviours apply to **R10 — Faculty** only. R05 remains **Principal**.

---

## 3. Decision entries

### US-028 — Compliance Activity History

| Field | Content |
|---|---|
| Approval status | **Business decisions APPROVED** (partial technical gates remain) |
| A. Metadata retained | Actor/user ID; actor role; activity performed; timestamp; college reference; module/record reference; outcome where applicable. **Do not** duplicate evidence files, full audit payloads, or authoritative shared-audit records. |
| B. Original event reference | CADM-07 retains a **reference** to the original audit event; deeper detail retrieved from Shared Audit Service under its policy; CADM-07 **never** modifies the original event. |
| C. Visibility | **R04 — College Administrator:** all compliance activity metadata within own college. **R31 — Registrar:** all within own college. **R10 — Faculty:** own activities only. **R08 — Head of Department:** own activities only. |
| D. Retention | Institute Administration **defines** retention policy; a responsible **platform** service **enforces** it; **duration undecided — must not be invented**. |
| Remaining open decisions | Exact retention duration; named enforcing platform service; metadata-store shape (not invented here); confirmation CO-22 / CO-33 text once Blueprint Change-log exists; whether **R05 — Principal** receives any history visibility (not granted in the corrected visibility table). |

**CSV conflict:** Existing US-028 AC gave college-wide history only to R04 and **own-only** to Principal (R05), HOD (R08), **and Registrar (R31)**. Corrected owner decision: **R31 college-wide**; **own-only for R10 Faculty and R08 HOD** (not R05 Principal). **Acceptance criteria must change.**

---

### US-031 — College Audit Event Search and Detail

| Field | Content |
|---|---|
| Approval status | **Business decisions APPROVED**; **technical contract still outstanding** |
| A. Access | **R04 — College Administrator:** college-wide search/view in own college. **R31 — Registrar:** college-wide search/view in own college. **R05 — Principal:** **no access** through this feature. **R10 — Faculty:** **no access** through this feature. **R08 — Head of Department:** **no access** through this feature. |
| B. Filters | Date range; user; module; action; record reference; outcome. |
| C. Details | Event reference; user and role; action; timestamp; module/service; record reference; outcome; original details where authorised — **subject to published source contract**. |
| D. Source / failure | Shared Audit authoritative; no duplicate audit DB in CADM-07; empty ≠ unavailable; clear unavailable message; never present synthetic fixtures as real. |
| E. Outstanding tech dependency | Shared Audit Service must publish approved **college-scoped read** contract (fields, filters, pagination, detail). |
| Remaining open | Contract publication; whether constrained-V1 desk allowlist for R05/R08 remains for other panels only (search API must still deny). |

---

### US-032 — Published Control Checklist

| Field | Content |
|---|---|
| Approval status | **Business decisions APPROVED**; **IADM-07 contract still outstanding** |
| A. Access | **R04 — College Administrator:** college-wide read-only applicable published controls in own college. **R31 — Registrar:** same college-wide read-only. **R05 — Principal:** **no access** through this feature. **R10 — Faculty:** **no access** through this feature. **R08 — Head of Department:** **no access** through this feature. |
| B. Information | Only IADM-07-published fields (name/ref, description, area, mandatory/optional if published, effective/due dates if published, publication status, link to authoritative detail). No invented fields. |
| C. Lifecycle | Latest published version; withdrawn = not active applicable; preserve historical refs/status when source provides; no silent rewrite/delete; applicability follows IADM-07 only. |
| D. Failure | IADM-07 unavailable → clear unavailable message (not empty checklist). |
| E. Outstanding tech dependency | IADM-07 published-control + college-applicability **read** contract. |

---

### US-033 — Evidence Submission

| Field | Content |
|---|---|
| Approval status | **Business decisions APPROVED**; **storage ownership/contracts still outstanding** |
| A. Ownership | Document/Evidence Storage Service owns files/storage/retrieval/file access. CADM-07 owns **submission workflow** + approved metadata/refs only. Shared Audit authoritative for auditable activity. **No evidence bytes in CADM-07 DB.** |
| B. Submit permissions | **R04 — College Administrator** and **R31 — Registrar:** submit within own college. **R05 — Principal**, **R10 — Faculty**, and **R08 — Head of Department:** **no submission authority by default**. |
| C. File security | Approved formats; max size by storage owner; server-side type/content validation; malware scan; authenticated access; no public URLs; audit attribution. **Do not invent** final allowlists/sizes. |
| D. Metadata | Submission ref; control ref; college; document ref; submitter; timestamp; file name/type/size; status. |
| E. Workflow | Select control → upload → storage validates/stores → CADM-07 records metadata/ref → Shared Audit records activity → confirmation/ref → available to separate review. Storage OK + CADM-07 fail ⇒ **must not report success**; orphaned-file handling required. |
| F. Outstanding | Storage ownership, classification, object-access, upload rules, limits, retention/deletion, attribution formally established. |

---

### US-034 — Evidence Review and Separation of Duties

| Field | Content |
|---|---|
| Approval status | **Business decisions APPROVED**; **reviewer/approver formalisation + IAM mapping still outstanding** |
| A. Review | Designated Compliance Reviewers may review assigned submissions. **R04 — College Administrator** and **R31 — Registrar** may review others only with **explicit reviewer** authority. **R10 — Faculty** may review submissions from another Faculty member or a Student when the submission is **explicitly assigned** to that Faculty member (assignment-based — not unrestricted college access). **R08 — Head of Department** has **no default** reviewer authority. |
| B. Approval | Separate permission; recommend vs final approve; no self-approve; same person must not submit+review+approve same item. **Do not invent canonical roles.** |
| C. Edit/delete | Submitter may edit/delete before reviewer/approver action; then locked; history preserved; concurrency protection. |
| D. Decisions | Accepted / Rejected / More information required — reason required. |
| E. Rejection | Preserve rejected; reason; notify submitter; new submission allowed; never overwrite previous. |
| F. Review record | Submission ref; reviewer id/role; timestamp; decision; comments; approver id/time/outcome where applicable. |
| G. Audit / ownership | All actions auditable via Shared Audit; backend enforces; fail-safe if audit unavailable; files stay in storage; IAM/CADM-03 owns role/permission admin. |
| Remaining open | Formal reviewer/approver grants; CADM-03 assignment model. |

---

### US-035 — Remediation Tracking

| Field | Content |
|---|---|
| Approval status | **Business decisions APPROVED** (workflow proposed accepted); **formal contract alignment still outstanding** |
| A. Creation | **R04 — College Administrator** and **R31 — Registrar** initiate in college; authorised reviewer may recommend open; must reference control (+ evidence when applicable); no invented auto scores. |
| B. Assignment | Authorised R04/R31 assign to same-college eligible person; assignment separately permission-controlled. |
| C. Record fields | Remediation ref; control ref; evidence ref; issue; assignee; created; due if approved; status; resolution; closure id/time. |
| D. Workflow | **Open → Assigned → In Progress → Submitted for Review → Closed**; plus Returned for Correction; Reopened where authorised. |
| E. Closure / SoD | Authorised reviewer/approver closes after verify; assignee cannot close own work; creator cannot automatically approve closure. |
| F. Control changes | Preserve original control ref/version; withdrawal must not silently delete remediation; history traceable. |
| G. Deadlines | Explicit or from authoritative published rule; overdue from approved due date only; no invented scoring. |
| H. Audit | Creation/assignment/reassignment/status/comments/closure; full transition history; Shared Audit authoritative. |
| I. Outstanding | Fields, assignment/closure authority, transitions, SoD rules need formal approval + contract alignment (owner text still lists this). |

---

### US-036 — Investigation Notes

| Field | Content |
|---|---|
| Approval status | **Business decisions APPROVED**; retention duration + platform enforcer still open |
| A. Create | **R04 — College Administrator** and **R31 — Registrar** may create notes within own college. Designated Compliance Reviewers may create notes for assigned investigations. **R10 — Faculty** may create notes only for investigations explicitly assigned to them. **R08 — Head of Department** has **no default** investigation-note authority. |
| B. Visibility | R04/R31: all investigation notes within own college. Assigned reviewers: notes for assigned investigations. **R10 — Faculty:** notes for investigations assigned to them. Other users: no access by default. |
| C. Fields | Note ref; investigation ref; control ref; author id/role; created; content; modified; status. |
| D. Edit/delete | Author edit before formal review/closure; then immutable; **no permanent deletion**; corrections = additional entries. |
| E. Attachments | **None** in initial implementation; evidence via US-033; multi-author notes; no edit of others' notes; no messaging. |
| F. Audit / retention | Notes never modify shared audit events; create/modify auditable; fail-safe; Institute Admin defines retention; platform enforces. |
| G. Confidentiality | College-level; no cross-college; no export/download by default. |

---

### US-037 — Evidence Download and Export

| Field | Content |
|---|---|
| Approval status | **Business decisions APPROVED** including **mandatory bulk ZIP**; storage contracts still outstanding |
| A. Download | **R04 — College Administrator** / **R31 — Registrar:** within own college, subject to **explicit** download permission. Designated Compliance Reviewer: assigned investigations, subject to permission. **R10 — Faculty:** explicitly authorised investigations only. **R08 — Head of Department:** **assigned department only** — must never access or download evidence belonging to another department; server-side enforcement. |
| B. Bulk export | **In scope** — ZIP required; authorised refs only; per-file same scope checks; **HOD (R08) ZIP exports = assigned department only**; no public links; separate export permission + audit. **Must not defer ZIP.** |
| C. Mechanism | Files remain in storage; CADM-07 via authorised interface; short-lived expiring links; auditable. |
| D. Restrictions | Approved formats; max size by storage owner; recheck at download; college/dept isolation; revoked perms block; view ≠ download. |
| E. Historical / rejected | Rejected kept; historical download needs explicit permission; control withdrawal ≠ erase evidence; retention/legal-hold respected. |
| F. Audit fields | User/role; college; document ref; control; timestamp; purpose where required; success/failure. |
| G. Failure | Clear unavailable; no fake/cached links; no success on failure; attempt audit where supported. |
| H. Retention | Institute Admin defines; Storage Service enforces file retention/deletion; CADM-07 must not independently delete; legal-hold protected. |
| I. Prohibited | Public links; unrestricted downloads; download without explicit permission; unapproved export formats; unauthorised packages. |

---

## 4. Cross-cutting remaining open decisions

1. **Retention durations** for history metadata, notes, evidence — undecided.  
2. **Named platform service** that enforces retention (history/notes).  
3. **Canonical permission keys** for submit / review / approve / remediate / notes / download / export — **not invented**; gap for IAM/CADM-03 mapping.  
4. **R05 — Principal** history visibility — not granted in corrected US-028 table; confirm if intentional omission.  
5. **Blueprint V1.1** and **Change-log / Carry-Over** files — still **NOT FOUND** on disk.  
6. Formal publication of Shared Audit / IADM-07 / Storage contracts.  
7. Whether US-035 “outstanding dependencies” clause means workflow is business-accepted but still needs a signed service contract before build.

---

## 5. Confirmation

- No service code, frontend, migrations, infrastructure, commit, or push performed by this register / correction task.  
- Role names follow RBAC Matrix V3.0; Principal (R05) and Faculty (R10) are not interchanged.
