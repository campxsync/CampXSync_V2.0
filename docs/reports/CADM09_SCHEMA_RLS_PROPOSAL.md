# CADM-09 Timetable Management — PostgreSQL Schema & Forced-RLS Proposal

**Date:** 2026-12-08  
**Status:** **PROPOSAL ONLY** — no migration executed, no DDL applied, no tables or columns created.  
**Design Pattern:** Follows `CADM-06` / `CADM-08` (small, metadata-lean, `ENABLE` + `FORCE ROW LEVEL SECURITY`, `tenant_id` + `college_id` isolation, `row_version` optimistic concurrency).  
**Compatibility Constraint:** Preserves `acd.timetables`, `acd.timetable_versions`, `acd.timetable_entries`, and `acd.timetable_conflicts` table names so existing `ACD-06` Attendance (`PostgresAttendanceRepository` `LEFT JOIN acd.timetable_entries`) and `ACD-05`/`CADM-09` queries are not broken.

---

## 1. Existing DEV Inventory (Read-Only Query Results)

| Table | RLS Enabled | RLS Forced | DEV Row Count | Notes |
|---|---|---|---|---|
| `acd.timetables` | `true` | **`false`** | `1` (`PUBLISHED`) | Has `tenant_id`, `college_id`, `term_id`, `batch_id`, `name`, `status`, `row_version`, `deleted_at`. |
| `acd.timetable_versions` | `true` | **`false`** | `1` (`PUBLISHED`) | Has `tenant_id`, `timetable_id`, `version_no`, `status`, `published_at`, `change_note`, `row_version`, `deleted_at`. **Missing `college_id`.** |
| `acd.timetable_entries` | `true` | **`false`** | `16` (`13` active, `3` soft-deleted) | Has `tenant_id`, `timetable_version_id`, `section_id`, `subject_id`, `employee_id`, `room_id`, `day_of_week`, `start_time`, `end_time`, `entry_type`, `valid_from`, `valid_to`, `row_version`, `deleted_at`. **Missing `college_id` and period-slot FK.** |
| `acd.timetable_conflicts` | `true` | **`false`** | `0` | Has `tenant_id`, `timetable_version_id`, `conflict_type`, `entry_a_id`, `entry_b_id`, `severity`, `detail`, `resolved_at`, `row_version`, `deleted_at`. **Missing `college_id`.** |
| Period / slot templates | N/A | N/A | `0` (not in DB) | Currently only an unused in-memory `WeeklyTemplate` class (`TimetableModels.java:648-680`). |
| Idempotency store | N/A | N/A | `0` (not in DB) | Currently only an in-memory `ConcurrentHashMap` (`TimetableDomainService.java:81`). |

---

## 2. Smallest Proposed Table Set (6 Tables Total in `acd` Schema)

### 2.1 `acd.timetables` (Existing — Harden)
Stores the college-scoped timetable header for a `(college_id, term_id, batch_id)` context.
- **Primary Key:** `id uuid`
- **Columns (existing):** `tenant_id uuid NOT NULL`, `college_id uuid NOT NULL`, `term_id uuid NOT NULL`, `batch_id uuid NULL`, `name text NOT NULL`, `status text NOT NULL`, `created_at`, `updated_at`, `created_by`, `updated_by`, `row_version integer NOT NULL DEFAULT 1`, `deleted_at timestamptz NULL`.
- **Concurrency Token:** `row_version` (checked on `UPDATE ... WHERE id = ? AND tenant_id = ? AND college_id = ? AND row_version = ?`; 0 rows updated → HTTP `409 Conflict`).
- **Proposed Additions:** `FORCE ROW LEVEL SECURITY` + `college_id` check in RLS policy.

### 2.2 `acd.timetable_versions` (Existing — Harden & Extend)
Stores immutable published/superseded versions and mutable draft revisions.
- **Primary Key:** `id uuid`
- **Foreign Key:** `timetable_id uuid NOT NULL REFERENCES acd.timetables(id)`
- **Proposed Additions:**
  - `college_id uuid NOT NULL` (backfilled from `acd.timetables.college_id` before `NOT NULL` constraint).
  - `published_by uuid NULL`, `superseded_at timestamptz NULL`, `superseded_by_version_id uuid NULL REFERENCES acd.timetable_versions(id)`.
  - `period_template_id uuid NULL` (captures which template snapshot was used for the version; see §2.4).
  - `validation_summary jsonb NULL` (stores truthful check summary: `checked`, `conflict`, `warning`, `not_checked`, `dependency_unavailable` — no row payloads).
  - `CHECK (status IN ('DRAFT', 'VALIDATED', 'PUBLISHED', 'SUPERSEDED'))`.
- **Immutability Rule:** `PUBLISHED` and `SUPERSEDED` rows reject `UPDATE` on content/entries (only `PUBLISHED -> SUPERSEDED` transition on supersession when a new version is published).
- **Concurrency Token:** `row_version integer NOT NULL` (incremented on every draft metadata or entry mutation so stale draft writes are rejected with `409`).

### 2.3 `acd.timetable_entries` (Existing — Harden & Extend)
Stores individual scheduled slots within a `timetable_version_id`.
- **Primary Key:** `id uuid`
- **Foreign Keys:**
  - `timetable_version_id uuid NOT NULL REFERENCES acd.timetable_versions(id)`
  - `period_slot_id uuid NULL REFERENCES acd.timetable_period_slots(id)` (links to CADM-09 period/slot definition when period-based scheduling is used; `start_time`/`end_time` remain populated for display stability and `ACD-06` Attendance compatibility).
- **Columns (existing):** `tenant_id uuid NOT NULL`, `section_id uuid NULL`, `subject_id uuid NULL`, `employee_id uuid NULL`, `room_id uuid NULL`, `day_of_week smallint NOT NULL`, `start_time time NOT NULL`, `end_time time NOT NULL`, `entry_type text NOT NULL`, `valid_from date NULL`, `valid_to date NULL`, `row_version integer NOT NULL DEFAULT 1`, `deleted_at timestamptz NULL`.
- **Proposed Additions:**
  - `college_id uuid NOT NULL` (backfilled from `acd.timetables.college_id`).
  - `legacy_faculty_label text NULL` and `legacy_room_label text NULL` (read-only, unverified display metadata; see §5).
- **Concurrency Token:** `row_version` (on entry `PUT`/`DELETE`, plus parent `timetable_versions.row_version` bump in the same transaction).

### 2.4 `acd.timetable_period_templates` & `acd.timetable_period_slots` (New — Minimal Period Ownership)
Implements `OD-27` / `OD-28` / `AC-28` without duplicating `ACD-07` working days/terms.
- **`acd.timetable_period_templates`:**
  - `id uuid PRIMARY KEY`, `tenant_id uuid NOT NULL`, `college_id uuid NOT NULL`, `name text NOT NULL`, `template_version integer NOT NULL DEFAULT 1`, `is_active boolean NOT NULL DEFAULT true`, `created_at timestamptz NOT NULL`, `updated_at timestamptz NOT NULL`, `created_by uuid NULL`, `updated_by uuid NULL`, `row_version integer NOT NULL DEFAULT 1`, `deleted_at timestamptz NULL`.
- **`acd.timetable_period_slots`:**
  - `id uuid PRIMARY KEY`, `tenant_id uuid NOT NULL`, `college_id uuid NOT NULL`, `template_id uuid NOT NULL REFERENCES acd.timetable_period_templates(id)`, `slot_code text NOT NULL`, `label text NOT NULL`, `slot_order smallint NOT NULL`, `start_time time NOT NULL`, `end_time time NOT NULL`, `CHECK (end_time > start_time)`, `created_at timestamptz NOT NULL`, `row_version integer NOT NULL DEFAULT 1`, `deleted_at timestamptz NULL`.
- **Version Stability (`US-018` / `OD-28`):** Editing a template creates a new `template_version` (or new slot rows) and never mutates `start_time`/`end_time` already stored on `acd.timetable_entries` of `PUBLISHED`/`SUPERSEDED` versions.

### 2.5 `acd.timetable_conflicts` (Existing — Harden)
Stores persisted validation results per `timetable_version_id`.
- **Proposed Additions:** `college_id uuid NOT NULL`, `FORCE ROW LEVEL SECURITY`.

### 2.6 `acd.timetable_idempotency_keys` (New — Durable Repeat-Safe Writes)
Replaces the in-memory `ConcurrentHashMap` (`TimetableDomainService.java:81`).
- **Columns:** `id uuid PRIMARY KEY`, `tenant_id uuid NOT NULL`, `college_id uuid NOT NULL`, `idempotency_key text NOT NULL`, `http_method text NOT NULL`, `endpoint_path text NOT NULL`, `request_hash text NOT NULL`, `response_status integer NOT NULL`, `response_body jsonb NOT NULL`, `created_at timestamptz NOT NULL DEFAULT now()`, `expires_at timestamptz NOT NULL`.
- **Replay & Conflict Rule:** Unique on `(tenant_id, college_id, endpoint_path, idempotency_key)` where `expires_at > now()`. Same `request_hash` returns stored `(response_status, response_body)`; different `request_hash` returns `409 Conflict`.

---

## 3. Forced Row-Level Security (RLS) Design

Every one of the 6 tables above must have **both**:
```sql
ALTER TABLE acd.<table_name> ENABLE ROW LEVEL SECURITY;
ALTER TABLE acd.<table_name> FORCE ROW LEVEL SECURITY;
```
And unified `SELECT` / `INSERT` / `UPDATE` / `DELETE` policies for role `authenticated` (matching `cadm06` / `cadm08`):
```sql
USING (
  tenant_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'tenant_id', '')
  AND (
    coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '') = ''
    OR college_id::text = current_setting('request.jwt.claims', true)::json->>'college_id'
  )
)
```
*(Note: When `college_id` is required in JWT claims for college-scoped callers, tighten the `college_id` predicate to strict equality `college_id::text = coalesce(current_setting('request.jwt.claims', true)::json->>'college_id', '')` so empty `college_id` fails closed.)*

Java (`UserSecurityContext.executeInTransaction`) continues setting `SET LOCAL ROLE authenticated` and `set_config('request.jwt.claims', claimsJson, true)` with both `tenant_id` and `college_id` from verified Gateway headers.

---

## 4. Justified Indexes

| Table | Index | Justification |
|---|---|---|
| `acd.timetables` | `(tenant_id, college_id, term_id, batch_id) WHERE deleted_at IS NULL` | Fast context-selector lookup (`US-020`, `US-021`) without full table scan. |
| `acd.timetable_versions` | `UNIQUE (timetable_id, version_no) WHERE deleted_at IS NULL` | Enforces monotonic version numbering and fast version history (`US-025`). |
| `acd.timetable_versions` | `UNIQUE (timetable_id) WHERE status = 'PUBLISHED' AND deleted_at IS NULL` | Guarantees at most **one** current effective `PUBLISHED` version per timetable (`US-040`). |
| `acd.timetable_entries` | `(timetable_version_id, day_of_week, start_time) WHERE deleted_at IS NULL` | Powers grid rendering (`US-022`) and batch/section overlap conflict detection (`US-035`). |
| `acd.timetable_entries` | `(tenant_id, college_id, timetable_version_id)` | Supports RLS filter and college-scoped version queries. |
| `acd.timetable_period_slots` | `UNIQUE (template_id, slot_code) WHERE deleted_at IS NULL` | Prevents duplicate period codes within a template (`US-017`). |
| `acd.timetable_idempotency_keys` | `UNIQUE (tenant_id, college_id, endpoint_path, idempotency_key)` | Enforces atomic idempotency lookup (`US-030`). |
| `acd.timetable_idempotency_keys` | `(expires_at)` | Supports bounded cleanup of expired idempotency records. |

---

## 5. Existing Data Inventory, Carry-Over & Legacy Labels

1. **No silent migration:** Before any DDL, export a read-only snapshot of the existing `1` row in `acd.timetables`, `1` row in `acd.timetable_versions`, and `16` rows in `acd.timetable_entries` (`13` active, `3` soft-deleted).
2. **Backfill `college_id`:** Populate `college_id` on `acd.timetable_versions`, `acd.timetable_entries`, and `acd.timetable_conflicts` by joining `acd.timetables.id` (all within the same `tenant_id`), verify 0 `NULL` rows, then apply `NOT NULL`.
3. **Preserve legacy faculty/room labels read-only (`OD-44`, `AC-30`):**
   - Existing `acd.timetable_entries` rows may carry `employee_id` or `room_id`.
   - Do **not** delete or overwrite `employee_id`/`room_id` on existing rows.
   - Populate `legacy_faculty_label` / `legacy_room_label` (or render existing `employee_id`/`room_id` labels) **read-only with an explicit `"Unverified (legacy)"` badge** in the UI; never use them in V1 conflict validation, and do not allow new V1 drafts to write validated faculty/room allocations while `FAC-01` and Facilities/Room owners are absent.

---

## 6. Unresolved / Owner-Open Decisions

The following items cannot be decided from Step 0 alone and remain `OWNER-OPEN`:
1. **`OD-26`:** Approval of this 6-table schema, `college_id` strictness in RLS, and `acd` schema placement (vs `cadm09` schema).
2. **`OD-27` / `OD-28`:** Whether entries reference `period_slot_id` exclusively or allow explicit `start_time`/`end_time` overrides, and exact template versioning/effective-date rules.
3. **`OD-37`:** Which bulk-add validation findings are **hard errors** (rejecting the whole batch) vs **draft warnings** (saved with warning).
4. **`OD-39`:** Exact bulk-add row/payload/timeout caps (must be measured with synthetic fixtures after build).
5. **`OD-43`:** Whether to gate solely via `CAMPX_CADM09_ALLOWLIST` + existing `acd09.*` keys (keeping `acd09.approve` for R05 publish) or introduce additive `cadm09.*` keys.
6. **`OD-44`:** Whether legacy `employee_id`/`room_id` values on the 13 active DEV entries should be displayed as `"Unverified (legacy)"` or hidden on the active grid.
