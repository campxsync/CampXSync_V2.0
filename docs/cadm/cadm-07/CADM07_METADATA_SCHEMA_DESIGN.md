# CADM-07 — Metadata Schema Design (Proposal)

**Status:** Design proposal only — **no migrations, no tables created**  
**Owner direction:** Dedicated additive CADM-07 schema  
**Constrained V1:** Migration `20261207120000_cadm07_foundation_keys.sql` forbids durable cadm07 tables — **do not modify that migration**; a **future** additive migration requires separate owner authorisation  

---

## 1. Authority boundaries (must preserve)

| Data | Owner | CADM-07 stores |
|---|---|---|
| Audit event payloads | Shared Audit | **Reference id only** |
| Published controls | IADM-07 | **Control reference / version only** |
| Evidence file bytes | STM-06 / storage (if bound) | **Document reference + submission metadata** |
| Role / reviewer assignments | CADM-03 / IAM | **No duplicate assignment master** — read grants at runtime |
| Retention policy definitions | Institute Administration | Policy id / effective rule reference if needed |

---

## 2. Proposed schema namespace

**Proposed:** `cadm07` (additive, college-scoped, FORCE RLS)  

All entities below are **Proposed design** until separately approved.

### Cross-cutting columns (every table)

| Column | Purpose |
|---|---|
| `id` UUID PK | Surrogate |
| `tenant_id` UUID NOT NULL | Tenant |
| `college_id` UUID NOT NULL | College ownership |
| `created_at` / `created_by` | Attribution |
| `updated_at` / `updated_by` | Where mutable |
| `row_version` | Optimistic concurrency where required |
| `deleted_at` | Soft-delete only where policy allows; notes forbid permanent delete |

**RLS:** `FORCE ROW LEVEL SECURITY`; policies use `request.jwt.claims` college/tenant (same pattern as other CADM services).

---

## 3. Domain A — Compliance activity metadata (US-028)

### Proposed entity: `cadm07.compliance_activity`

| Column (proposed) | Notes |
|---|---|
| `actor_user_id` | Actor |
| `actor_role_code` | Role at time of activity |
| `activity_code` | Activity performed |
| `activity_at` | Timestamp |
| `module_ref` | Module / service reference |
| `record_ref` | Record reference |
| `outcome_code` | Nullable outcome |
| `audit_event_id` | **FK-like reference** to Shared Audit event id (no payload) |
| `control_ref` | Nullable control reference |

**Indexes (proposed):** `(college_id, activity_at DESC)`; `(college_id, actor_user_id, activity_at DESC)`; unique `(college_id, audit_event_id)` where event present.

**Visibility:** R04/R31 college-wide; R10/R08 own (`actor_user_id = caller`); **R05 Principal excluded by default** (owner decision).

**Retention / legal hold:** See `RETENTION_LIFECYCLE_DESIGN.md` — duration OWNER-OPEN.

**Deletion:** Soft or retain-until-policy; never delete Shared Audit rows.

---

## 4. Domain B — Evidence submission metadata (US-033 / 034 / 037)

### Proposed entity: `cadm07.evidence_submission`

| Column (proposed) | Notes |
|---|---|
| `submission_ref` | Business reference |
| `control_ref` / `control_version` | IADM-07 reference |
| `document_id` | Storage document reference |
| `submitter_user_id` / `submitter_role` | Attribution |
| `submitted_at` | Timestamp |
| `file_name` / `file_type` / `file_size_bytes` | Metadata only |
| `status` | Workflow status vocabulary **Owner approval required** before freeze |
| `locked_at` / `locked_reason` | After review/approval action |

### Proposed entity: `cadm07.evidence_review`

| Column (proposed) | Notes |
|---|---|
| `submission_id` | FK |
| `reviewer_user_id` / `role` | Assignment-based |
| `decision` | ACCEPTED / REJECTED / MORE_INFO_REQUIRED |
| `reason` | Required |
| `reviewed_at` | |
| `approver_user_id` / `approved_at` / `final_outcome` | Nullable until approval |

**Concurrency:** `row_version` on submission; reject edit if locked or version conflict.

**Bytes:** Never stored in CADM-07.

---

## 5. Domain C — Remediation (US-035)

### Proposed entity: `cadm07.remediation`

| Column (proposed) | Notes |
|---|---|
| `remediation_ref` | Business ref |
| `control_ref` / `control_version` | Preserved even if control withdrawn |
| `evidence_submission_id` | Nullable |
| `issue_description` | |
| `assignee_user_id` | Same college |
| `status` | Open → Assigned → In Progress → Submitted for Review → Closed (+ Returned / Reopened) |
| `due_at` | Only if approved rule/assignment |
| `resolution_details` | |
| `closed_by` / `closed_at` | |

### Proposed entity: `cadm07.remediation_transition`

Append-only history of status changes (actor, from, to, at, comment).

**SoD:** Assignee ≠ closer; creator cannot auto-approve closure (enforce in domain service).

---

## 6. Domain D — Investigation notes (US-036)

### Proposed entity: `cadm07.investigation_note`

| Column (proposed) | Notes |
|---|---|
| `note_ref` | |
| `investigation_ref` | Association |
| `control_ref` | Nullable |
| `author_user_id` / `role` | |
| `body` | Content |
| `status` | e.g. OPEN / IMMUTABLE |
| `supersedes_note_id` | For append-only corrections |

**Rules:** No attachments; no permanent delete; immutable after formal review/closure; corrections = new rows.

**Visibility:** R04/R31 college; assigned reviewers / R10 on assigned investigations; R08 no default.

---

## 7. Audit requirements

Every mutating operation must call Shared Audit (`audit.log_event`) with safe metadata; fail closed if audit unavailable when required.

---

## 8. Classification

| Item | Label |
|---|---|
| This schema | **Proposed design** |
| DDL / migration | **Owner decision required** then **Implementation not authorised** until separate phrase |
| Constrained V1 keys migration | **Do not modify** |
