# CADM-03 live apply → ACTIVE → revoke (DEV read-back)

**Request id:** `b77c549b-3113-4bdc-ba74-25d435c9bb1f`  
**Subject:** `619b460b-d7f9-46b6-b11a-56045a130a52` (`faculty.campx@gmail.com`)  
**Role:** `R39` → IAM role code `FACULTY_ADVISOR`  
**IAM assignment id:** `ff8ffe37-5fb8-4aa9-b198-3e356d44bbf8`  
**College:** `a0000000-0000-0000-0000-000000000002`  
**Demo:** `scripts/demo/cadm03_live_apply_revoke.mjs` → `DEMO.md`

## Workflow

| Step | Result |
|---|---|
| Submit (approvalRequired=false) | HTTP 201 → status **ACTIVE** (auto-apply) |
| Revoke | HTTP 200 → status **REVOKED** |

## `cadm03.assignment_requests`

| Field | Value |
|---|---|
| status | `REVOKED` |
| target_role_code | `R39` |
| iam_assignment_id | `ff8ffe37-5fb8-4aa9-b198-3e356d44bbf8` |

## `cadm03.status_history`

`SUBMITTED→VALIDATED→APPROVED→APPLYING→ACTIVE→REVOKED`  
ACTIVE note: `Assigned — takes effect at next sign-in/refresh`

## `iam.role_assignments`

| Field | Value |
|---|---|
| role_code | `FACULTY_ADVISOR` |
| deleted_at | `2026-12-02 10:49:36.044486+00` (soft-delete on revoke) |

## `audit.events` (shared)

| action | status | event_time |
|---|---|---|
| `CADM03_REQUEST_SUBMIT` | SUCCESS | 2026-12-02 10:49:26Z |
| `CADM03_ASSIGN_REVOKE` | SUCCESS | 2026-12-02 10:49:36Z |

`detail.collegeId` populated; column `college_id` null (reader matches detail).

## UI visibility

| Desk | Result |
|---|---|
| `/college/access/audit` | Shows `CADM03_ASSIGN_REVOKE` (screenshot `05_college_audit_cadm03_rows.png`) |
| IADM-08 `/platform/audit` | **Gap:** service health reports `persistence=none`; UI trail count 0 — shared rows not listed on platform desk yet |

## Schema grant fix (same slice)

Applied DEV migration `cadm03_schema_grants_authenticated` — `GRANT USAGE ON SCHEMA cadm03` + table DML to `authenticated`/`service_role` (RLS remains). Without this, mutations failed with `permission denied for schema cadm03`.
