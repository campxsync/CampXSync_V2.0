# CADM-08 Course Catalogue Import Adapter Report (Prompt 7)

**Date:** 2026-12-07  
**Environment:** DEV Supabase PostgreSQL (`azulbaxszsqxymqmlwfe`)  
**Module:** CADM-08 Integration & Data Sync (`cadm-08-integration-service`, port **8114**)  
**First destination:** ACD-01 Course Management (`course-management-service`, port **8083**)  
**Not changed:** ACD-01 code, Gateway code, other CADM services, Student module, non-`cadm08.*` permission rows

## Plain-language labels

| Code / term | Plain label |
|---|---|
| CADM-08 | Integration & Data Sync |
| ACD-01 | Course Management |
| R04 | College Admin |
| R05 | Principal |
| R07 | Dean |
| R08 | Head of Department (HOD) |
| R10 | Faculty |
| R31 | Registrar |
| `cadm08.import` | Narrow CADM-08 import permission key |
| `acd03.write` | Course / curriculum family write permission (ACD-01) |
| `CAMPX_CADM08_REAL_FLOWS` | Real-flows switch (service default off; non-prod start_stack on) |
| RLS | Row-level security (PostgreSQL) |
| OpenAPI | Published HTTP contract |
| tsc | TypeScript compiler check (`npx tsc --noEmit`) |
| 429 | HTTP Too Many Requests (Gateway rate limiter) |
| HMAC | Gateway signed headers (`X-Gateway-Timestamp`, `X-Gateway-Signature`) |

---

## Step A / D — Registry commits

| Step | Commit | Plain label |
|---|---|---|
| Before (Step A) | `135805ae` | docs(registry): mark CADM-08 course-import adapter work in progress |
| After (Step D) | *(filled after registry-after commit)* | docs(registry): CADM-08 course catalogue import live in non-prod |

---

## Preconditions

1. `docs/reports/GATEWAY_RATE_LIMITER_REPORT.md` — limiter built and verified for `acd01-bulk`, `cadm08-import`, `cadm08-export`, `cadm08-connection-test`. **Met.**
2. CADM-08 real-flows guard is only `CAMPX_CADM08_REAL_FLOWS` (no Gateway probe). Used as-is; non-prod `start_stack.ps1` sets true when unset; production/service default stays false. Recorded in `CADM08_BUILD_DEFAULTS.md`.
3. User identity to ACD-01: CADM-08 forwards the end-user `Authorization: Bearer` through the Gateway to ACD-01 bulk paths (Gateway does **not** strip `Authorization`). No CADM-08 service identity. Pattern: `CourseImportGatewayClient`.

---

## Matrix change request (do not edit owner RBAC matrix document)

| Role | Current matrix (as understood) | Requested CADM-08 change |
|---|---|---|
| Principal (**R05**) | View-only on CADM-08 | **View + course-catalogue import** (`cadm08.import` only; still no manage / connector) |
| College Admin (**R04**) | Manage on CADM-08 | **Unchanged manage**, but **cannot start course imports** (ACD-01 denies without `acd03.write`; UI hides the action with plain reason) |
| Registrar (**R31**), Dean (**R07**), HOD (**R08**), others | Denied / not allowlisted for this flow | **Stay denied** for course-import start in CADM-08 |

---

## What changed

### Permissions (additive `cadm08.*` only)

- Existing key `cadm08.import` reused (no new permission code).
- Principal (**R05**) granted via `iam.role_template_permissions` + rematerialized `iam.role_permissions` (`database/migrations/20261207193000_cadm08_principal_import_grant.sql`).
- Offline matrix: R05 = view + import + history.own; **not** manage / connector.
- Course-import **start** additionally gated to Principal only in `Cadm08PermissionMatrix.canStartCourseCatalogueImport` so R04 manage cannot start this destination flow.
- Non-`cadm08.*` permission hash **unchanged**: `n=723` / `bf4ab05a74868d0749196903f05ee01f`.
- Principal still cannot configure connectors / manage settings (`manage_ok=false`, `connector_ok` absent).

### Catalogue / adapter

- First real integration: **College course catalogue import (Course Management)** (`ACD01_COURSE_CATALOGUE_IMPORT`).
- Paths from ACD-01 OpenAPI: `POST /api/v1/courses/bulk/validate`, `POST /api/v1/courses/bulk/import`.
- Limits read from `CAMPX_ACD01_BULK_MAX_ROWS` / `CAMPX_ACD01_BULK_MAX_BODY_BYTES` (defaults 25 / 65536).
- CSV text intake (`CourseCsvIntake`); binary/spreadsheet/archive disabled (agent default pending owner).
- Validate / commit through Gateway with user Bearer; `Idempotency-Key` on commit; draft + partial-success messaging.
- History metadata row when history save on; audit `CADM08_COURSE_VALIDATE` / `CADM08_COURSE_COMMIT` (no row contents).
- UI `/college/integrations` + BFF actions `course-import-intake|validate|commit`.
- Real flows ON in non-prod via `start_stack.ps1`; allowlist R04,R05.

### Stories US-054…US-063 added; US-029 → Partial (academic courses built; STU/subjects unbuilt).

---

## Evidence

| Proof | Path / result |
|---|---|
| Unit tests (CADM-08) | **39/39** pass (`Cadm08CourseImportUnitTest` 5 + prior suites) |
| Frontend tsc | **0** errors (`npx tsc --noEmit`) |
| Live Gateway proof | `docs/reports/cadm08-course-import/evidence/LIVE_PROOF.json` — **14/14** PASS |
| Headed 1440×900 | `docs/cadm/cadm-08/evidence/course-import/headed/` |
| DB read-back | `acd.courses` code `CIMXD9PPH3OK` status **DRAFT** (id `4bcc6fb2-b30e-4432-a3f0-f48fcf9fe14d`) |
| Gateway suite | **201** tests, **2** failures (pre-existing unchanged): onboarding message; subject version **422** |
| Code scan | No direct `acd.*` JDBC in CADM-08 main; Kafka mentions only in US-047 unit assertion; no queue/worker in main |

### Live proof highlights

- Principal (**R05**): validate row statuses `VALID,VALID,INVALID`; commit `CREATED,DUPLICATE,REJECTED`; idempotent replay `idempotencyReplayed=true`.
- College Admin (**R04**): catalogue shows denial reason; intake **403**.
- Registrar (**R31**) / Faculty (**R10**): denied.
- Over-limit rows: **400** `CADM08_CSV_TOO_MANY_ROWS` before send.
- Forged college query: **403** scope violation.
- Gateway **429** demonstrated once with `Retry-After`.
- Marker absent from history JSON.

---

## Story classification (63)

Classes: **Demo-verified** | **API-ready** | **Partial** | **HELD**

| Class | Count | Notes |
|---|---|---|
| Demo-verified | **16** | Prior 11 + US-054,055,061 (headed/live) + US-057/058 live+headed where screenshots exist |
| API-ready | **35** | Includes US-056,059,060,062,063 with live/unit evidence |
| Partial | **5** | US-006,024,025 + US-029 (academic built / STU unbuilt) + missing personas |
| HELD | **7** | US-008,027,028,032,034,035,046 (US-029 left Partial) |
| **Total** | **63** | Prior 53 + 10 new |

Exact per-story table: see updated `docs/reports/CADM08_BUILD_REPORT.md`.

---

## Remaining owner decisions

1. Confirm Gateway rate/burst defaults (`acd01-bulk` 6/min burst 2; `cadm08-import` 10/min burst 3).
2. History retention policy (production history stays off).
3. Approved malware scanner before enabling binary/spreadsheet/archive intake.
4. Secret-management facility for connectors.
5. Export path (CADM-06 owner; IADM-05 EXPORT policy).
6. Confirm CSV-text-only intake as lasting policy vs future scanned files.
7. Owner RBAC matrix document update for R05 CADM-08 view+import (this report’s Matrix change request).

## Single remaining step

**None for limiter** — already verified. No infrastructure blocker. Operator note: full `start_stack.ps1` can self-stop under low RAM when it invokes `stop_stack.ps1`; proofs used a minimal Gateway + CADM-08 + ACD-01 + Next.js launch.

## Real blockers

**None.**
