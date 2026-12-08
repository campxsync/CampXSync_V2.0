# Platform Architecture Baseline — Conformance Checklist

Created for CADM-08 Blueprint V1.1 conformance tracking (Step 0 found no prior dedicated checklist file).

| Module | Port | Gateway route | UI → Gateway → Java → Postgres | Direct UI DB | Kafka claimed | Notes |
|---|---|---|---|---|---|---|
| CADM-05 Campus Resources | 8111 | `/api/v1/cadm/05` | Yes | No (new path) | No | Built in DEV |
| CADM-06 Reporting & Analytics | 8112 | `/api/v1/cadm/06` | Yes | No | No | Empty catalogue + fixture |
| CADM-07 Audit & Compliance | 8113 | `/api/v1/cadm/07` | Yes | No | No | Constrained V1 |
| **CADM-08 Integration & Data Sync** | **8114** | **`/api/v1/cadm/08`** | **Yes** | **No** | **No** | Empty catalogue + fixture + guards; export HELD; history SWITCH-OFF |
| **CADM-09 Timetable Management** | **8087** | **`/api/v1/academics/timetables`, `/api/v1/timetables`** | **Yes (new CADM-09 paths)** | **No (UI)** | **No** | Empty-default `CAMPX_CADM09_ALLOWLIST`; `FORCE RLS`; `GatewayHmacVerifier` + `timetable-bulk` rate group; `FAC-01`/room/HOD-dept/student/parent HELD |

## CADM-08 checklist row evidence

- Service: `services/administration-services/cadm-08-integration-service`
- Additive keys: `cadm08.*` (7) — hash proof in `docs/cadm/cadm-08/evidence/S0_MIGRATION_AND_HASH_PROOF.md`
- Schema: `cadm08.operation_history` FORCE RLS metadata-only
- UI: `/college/integrations` + BFF `/api/college/integrations`
- Defaults: `docs/reports/CADM08_BUILD_DEFAULTS.md`
