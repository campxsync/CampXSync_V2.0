# CADM-07 — Retention & Lifecycle Design

**Status:** Design matrix — **durations not invented**  
**Policy owner (owner decision):** Institute Administration  
**Enforcement (owner decision):** Responsible platform service (must be **named** — currently OPEN)  
**Implementation of jobs / config changes:** Not authorised  

---

## 1. Verified existing capabilities

| Capability | Status | Evidence |
|---|---|---|
| Platform data-retention config tables | **Incomplete** | `cfg.data_retention_policies` — institute-admin CRUD (`PostgresDataGovernanceRepository`, `/api/v1/admin/data-governance/retention`) |
| Audit retention policies table | **Incomplete** | `audit.retention_policies` (+ legal_hold in schema/RLS); **no** Java accessors found under `services/**` for this table |
| IADM-05 retention rules | **Incomplete** (separate track) | `gov.retention_rules` propose/list — not CADM-07-bound; durations often TBC |
| STM-06 document retention metadata | **Incomplete** | `retention_policy_code` + `getRetentionInfo` with hardcoded `RET_*` — student docs; not CADM evidence binding |
| CADM-07-bound retention enforcer / job class | **NOT FOUND** | No `RetentionEnforcer` (or equivalent) under `services/**` |
| Durations for CADM-07 categories | **NOT FOUND** | Must not invent |

---

## 2. Retention policy matrix

| Category | Policy owner | Enforcing service | Retention start event | Duration | Legal hold | Deletion authorisation | Deletion execution | Audit | Reference integrity |
|---|---|---|---|---|---|---|---|---|---|
| Compliance activity metadata (US-028) | Institute Administration | **TBD — Owner name platform service** | Activity recorded / `activity_at` | **OWNER-OPEN** | Hold blocks purge | Institute Admin / platform policy | Enforcer only — not CADM-07 ad hoc | Purge attempts audited | Keep `audit_event_id` resolvable or mark tombstone if event aged per Shared Audit policy |
| Evidence **files** (US-033/037) | Institute Administration | Document/Evidence Storage (STM-06 if bound) | Submission stored | **OWNER-OPEN** | Hold blocks file delete | Storage owner per policy | Storage service only; CADM-07 must not independently delete bytes | Download/delete audited | CADM metadata may outlive or short-live vs file — **Owner decide** |
| Evidence submission metadata | Institute Administration | Platform enforcer TBD | Submission created | **OWNER-OPEN** | Hold | As policy | Soft-delete / retain | Audited | Preserve rejected submissions historically |
| Remediation records | Institute Administration | Platform enforcer TBD | Remediation created / closed | **OWNER-OPEN** | Hold | As policy | Soft-delete; never silent wipe on control withdrawal | Transition history retained | Keep control_version even if IADM-07 withdraws |
| Investigation notes | Institute Administration | Platform enforcer TBD | Note created | **OWNER-OPEN** | Hold | As policy | **No permanent delete** — immutability / redact policy **Owner decide** | Create/correct audited | Confidential; no default export |

---

## 3. Owner decisions still required

1. Exact retention **duration** per category (or reference to an existing Institute Admin policy id).  
2. **Named** responsible platform service for metadata/notes enforcement.  
3. Behaviour when Shared Audit event is purged but CADM-07 still holds reference.  
4. Notes: legal redact vs retain forever under hold.  

---

## 4. Classification

| Item | Label |
|---|---|
| This matrix | **Proposed design** |
| Durations / enforcer name | **Owner decision required** |
| Retention jobs | **Implementation not authorised** |
