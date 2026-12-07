# ACD-01 Bulk Import Contract Hardening Report (CADM-08 first destination)

**Date:** 2026-12-07  
**Environment:** DEV Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`)  
**Owner module:** ACD-01 Course Management (`course-management-service`, port **8083**)  
**Not changed:** CADM-08 service, Student module, other ACD services (except additive Gateway route entries for ACD-01 bulk)

## Plain-language labels

| Code / term | Plain label |
|---|---|
| ACD-01 | Course Management |
| CADM-08 | Integration & Data Sync |
| R04 | College Admin |
| R05 | Principal |
| R07 | Dean |
| R08 | Head of Department (HOD) |
| R09 | Program Coordinator |
| R31 | Registrar |
| R10 | Faculty |
| `acd03.write` | Course / curriculum family write permission key |
| RLS | Row-level security (PostgreSQL) |
| OpenAPI | Published HTTP contract document |
| HMAC | Gateway signed headers (`X-Gateway-Timestamp`, `X-Gateway-Signature`) |
| tsc | TypeScript compiler check (not required for this Java-only change) |

---

## Step A / D — Registry commits

| Step | Commit | Plain label |
|---|---|---|
| Before (Step A) | `7924a05a` | docs(registry): mark ACD-01 bulk-import contract hardening in progress |
| After (Step D) | *(this commit after report)* | docs(registry): ACD-01 bulk-import contract published for CADM-08 |

---

## Step B — Read-only reconfirmation (before code)

### Callers of `POST /api/v1/courses/bulk/import`

| Caller | Evidence |
|---|---|
| Unit test `CourseDomainServiceTest.testBulkImportCoursesWithRowLevelErrorIsolation` | `services/.../CourseDomainServiceTest.java` |
| Docs / reports only | `CADM08_IMPORT_CONTRACT_CANDIDATES_REPORT.md`, CADM-02 academic status report |
| UI / scripts / other services | **NOT FOUND** |

### DEV persistence mode

`start_stack.ps1` launches ACD-01 with `-Dcampx.persistence.mode=postgres`. Live proofs ran in PostgreSQL mode against DEV.

### Course-write permission keys and single-create enforcement

- Permission key for course insert: **`acd03.write`** (RLS `courses_insert`; Java `requireAcd03PermissionInPostgres(..., "acd03.write")` on version/prereq writes).
- Single `POST /api/v1/courses` relies on trusted context + RLS (no separate bulk-style Java gate historically).
- DEV template holders of `acd03.write`: Academic Admin, Dean (**R07**), HOD (**R08**), Principal (**R05**), Program Coordinator (**R09**). **Not** College Admin (**R04**), Registrar (**R31**).

### Findings recorded (describe, do not exploit)

Appended to `docs/audits/rbac-implementation/FINDINGS_REGISTER_OPEN.md`:

1. **FINDING-ACD01-BULK-01** — bulk handler historically had no visible role gate (`handleBulkImportCourses`).
2. **FINDING-ACD01-BULK-02** — bulk path lacked explicit Gateway registration (prefix-only).
3. **FINDING-ACD01-BULK-03** — R04 lacks `acd03.write` while CADM-08 non-prod allowlist includes R04.

---

## What changed (additive)

### Endpoints

| Method | Path | Behaviour |
|---|---|---|
| `POST` | `/api/v1/courses/bulk/validate` | Validate-only; same row rules; no persist; `Idempotency-Key` optional |
| `POST` | `/api/v1/courses/bulk/import` | Commit; re-validates each row; creates **DRAFT**; partial success; `Idempotency-Key` **mandatory** |

### Envelope (both)

- `totalSubmitted`, `successCount`, `failedCount`, `idempotencyReplayed`
- `rows[]`: `rowIndex` (**0-based**), `courseCode`, `status` (`VALID`/`INVALID` or `CREATED`/`REJECTED`/`DUPLICATE`), `courseId` when created, `errorCode`, `message`
- Commit also keeps `importedCount` / `importedCourseIds` / `errors` for backward compatibility with existing unit test

### Other additive pieces

- Role gate: `acd03.write` on both paths (postgres mode)
- College from Gateway headers only; body `collegeId`/`tenantId` mismatch → `403 ACD_COLLEGE_SCOPE_DENIED`
- Idempotency: college(tenant) + operation + key; replay vs `409 IDEMPOTENCY_KEY_CONFLICT`
- Limits: configurable max rows / body bytes (defaults file)
- Shared audit: one `COURSE_BULK_IMPORT` summary per commit (counts + idempotency ref; **no row contents**)
- Gateway explicit routes + reserved rate group name `acd01-bulk` (not implemented)
- OpenAPI: `services/academic-services/course-management-service/openapi.yaml`

---

## Evidence paths

| Artifact | Path |
|---|---|
| Live proof JSON | `docs/reports/acd01-bulk-import/evidence/LIVE_PROOF.json` |
| Defaults | `docs/reports/ACD01_BULK_IMPORT_DEFAULTS.md` |
| OpenAPI | `services/academic-services/course-management-service/openapi.yaml` |
| Gateway routes doc | `services/academic-services/course-management-service/API_GATEWAY_ROUTES.md` |
| Findings register | `docs/audits/rbac-implementation/FINDINGS_REGISTER_OPEN.md` |
| Proof script | `scripts/dev/acd01_bulk_import_live_proof.mjs` |

### Live DEV results (PostgreSQL)

| Check | Result |
|---|---|
| Gateway route reachable (not 404) | HTTP **401** unauth probe — expected |
| Commit mixed batch | CREATED / DUPLICATE / REJECTED; successCount=1 |
| Imported status | DB row `BLKMXD83M9QC1` → **DRAFT** |
| Idempotency replay | `idempotencyReplayed=true`, no new row |
| Idempotency conflict | HTTP **409** `IDEMPOTENCY_KEY_CONFLICT` |
| Forged college | HTTP **403** `ACD_COLLEGE_SCOPE_DENIED` |
| Over-limit (26 rows) | HTTP **400** `ACD_BULK_LIMIT_EXCEEDED` |
| Audit | `COURSE_BULK_IMPORT` detail counts + key only; college + Principal actor |
| Role matrix | R05/R08 **200**; R04/R31/R10 **403** |
| Timing @25 rows | **6408 ms** (default maxRows=25 under 10s Gateway budget) |

### Permission hash (non-mutating — no IAM DDL)

| Check | Count | MD5 |
|---|---|---|
| `iam.permissions` | 730 | `67ffc8ac98d4e3db9c0c155985260dca` |
| `iam.role_template_permissions` (active) | 2371 | `7ea05f305eff9a372f01943c9dfa0840` |

Before = after (no permission vocabulary changes).

### Tests

| Suite | Result |
|---|---|
| ACD-01 Maven `mvn test` (`-Dcampx.persistence.mode=inmemory`, auth off) | **134** run, **0** failures, **38** skipped |
| Includes new `CourseBulkImportContractTest` | PASS |

---

## Measured limits → chosen defaults

See `ACD01_BULK_IMPORT_DEFAULTS.md`. Summary: **maxRows=25**, **maxBodyBytes=65536**, both agent defaults pending owner confirmation.

---

## Findings (summary)

1. Historical ungated bulk handler — mitigated with `acd03.write`.
2. Explicit Gateway registration added; rate limiter group `acd01-bulk` reserved only.
3. R04 cannot import courses under current IAM; CADM-08 adapter should use a writer that holds `acd03.write` (e.g. Principal **R05**) or owner must grant R04.

---

## Carry-over

1. Implement Gateway rate limiter for group `acd01-bulk`.
2. CADM-08 adapter to call these published APIs (next CADM-08 step).
3. Owner confirmation of maxRows / maxBodyBytes.
4. Missing personas from earlier reports (R02, R07 live matrix optional expansion, R24, R28, R34, R35, R38, R39) remain **Partial** — not created.
5. Optional: treat JSON `null` courseCode distinctly from string `"null"` in extract parser (unit tests already cover Java `null`).
6. `restart_service.ps1` does not yet list course-management-service (ops convenience).

---

## Real blockers

**None.** No new infrastructure, tools, or dramatic design change required.

---

*End of report.*
