# Project Service and API Inventory (V2.2)

**Inspection date:** 2026-12-10 (V2.2 HRMS Wave Update)  
**Branch tip:** `feature/java-backend-integration` @ `17840b87`  
**LPR tip:** `d7c9cc3f19c624fefc8061a2dcafb4b1a28fb406`  
**No branch switch / commit / push / migration / production access**  


Endpoint request/response bodies: **NOT VERIFIED** in bulk this pass — cite OpenAPI/module reports where present (e.g. ACD-01 bulk). Distinguish: source exists ≠ build ≠ start ≠ health ≠ E2E.


**Tip:** `origin/feature/java-backend-integration` @ `b7822ca19ccaaafce322b71c1270f1bba1878ebb`  
**Gateway:** `api-gateway/.../GatewayConfig.java`  
**Startup:** `scripts/dev/start_stack.ps1`  
**Nested service POMs:** 39 (VERIFIED)

## Service catalogue

| Module | Directory | Responsibility | Port | Gateway prefix | Entrypoint | Status |
| --- | --- | --- | --- | --- | --- | --- |
| API Gateway | api-gateway | Ingress JWT+HMAC, routing, rate limits | 8080 | `/api/v1/*` | GatewayConfig VERIFIED | Built DEV REPORTED |
| ADM-01 Institute Admin | institute-admin-service | Legacy institute admin | 8081 | `/api/v1/admin`, `/api/v1/user` | Application VERIFIED | Built DEV |
| ADM-02 College Admin | college-admin-service | Legacy college admin | 8082 | `/api/v1/college-admin` | Application VERIFIED | Built DEV; **not in `start_stack`** |
| ACD-01 Course | course-management-service | Courses + bulk import | 8083 | `/api/v1/courses` + bulk | Application VERIFIED | Built DEV |
| ACD-02 Curriculum | curriculum-service | Curricula | 8084 | `/api/v1/curricula` | VERIFIED | Built DEV |
| ACD-03 Subject | subject-management-service | Subjects | 8085 | `/api/v1/subjects` | VERIFIED | Built DEV |
| ACD-04 Batch | batch-management-service | Batches | 8086 | `/api/v1/batches` | VERIFIED | Built DEV |
| ACD-05 Timetable | timetable-management-service | Timetables | 8087 | `/api/v1/timetables` | VERIFIED | Built DEV |
| ACD-06 Attendance | attendance-service | Attendance | 8088 | `/api/v1/attendance` | VERIFIED | Built DEV |
| ACD-07 Calendar | academic-calendar-service | Calendars/terms/events | 8089 | `/api/v1/calendars` | VERIFIED | Built DEV |
| ACD-08 Learning Resources | learning-resource-service | Resources | 8090 | `/api/v1/resources` | VERIFIED | Built DEV |
| ACD-09 Assessment | assessment-mapping-service | Assessments | 8091 | `/api/v1/assessments` | VERIFIED | Built DEV |
| ACD-10 Analytics | analytics-service | Analytics | 8092 | `/api/v1/analytics` | VERIFIED | Built DEV |
| STM-01 Student | student-service | Student domain (+ STM-07 host) | 8093 | `/api/v1/students` | StudentApplication VERIFIED | Demo-verified REPORTED |
| STM-02 Admissions | admissions-service | Admissions | 8094 | `/api/v1/admissions` | VERIFIED | Built DEV; **not in `start_stack`** |
| STM-03 Enrollment | enrollment-service | Enrolment | 8095 | `/api/v1/enrollment` | VERIFIED | Demo-verified REPORTED; **not in `start_stack`** |
| STM-04 Lifecycle | lifecycle-service | Lifecycle | 8096 | `/api/v1/lifecycle` | VERIFIED | Demo-verified REPORTED |
| STM-05 Guardians | guardian-service | Guardians | 8097 | `/api/v1/guardians` | VERIFIED | Demo-verified REPORTED; **not in `start_stack`** |
| STM-06 Documents | document-service | Documents | 8098 | `/api/v1/documents` | VERIFIED | Demo-verified REPORTED |
| IADM-01…08 | iadm-01…08-*-service | Platform admin suite | 8099–8106 | `/api/v1/iadm/01`…`/08` | Applications VERIFIED | Demo-verified REPORTED |
| CADM-01…06 | cadm-01…06-*-service | College admin suite | 8107–8112 | `/api/v1/cadm/01`…`/06` | Applications VERIFIED | Demo/Built REPORTED |
| CADM-07 | **MISSING** (never committed) | Audit & compliance | 8113 | `/api/v1/cadm/07` routed | Directory ABSENT | **NOT STARTED** + wiring PARTIAL; registry CONFLICTING |
| CADM-08 | cadm-08-integration-service | Integrations | 8114 | `/api/v1/cadm/08` | Application VERIFIED | Built DEV REPORTED |
| Next.js UI | frontend | ERP UI | 3000 | — | Scripts VERIFIED | DEV |
| EXAM/FAC/AI/COMM/IDN | `*/.gitkeep` | Placeholders | — | — | Empty VERIFIED | NOT STARTED |

## Gateway auth patterns (DOCUMENTED + VERIFIED config)

JWT claim forwarding; HMAC `X-Gateway-Timestamp` / `X-Gateway-Signature`; data-movement rate-limit groups (REPORTED); cutover `gone://` tombstones for legacy admin config/billing paths (VERIFIED).

## Health

Live health **NOT VERIFIED** this audit. Suggested (DOCUMENTED): `scripts/dev/check_stack.ps1`.

## `start_stack.ps1` coverage (VERIFIED vs script)

**Ports cleared:** 8080, 8081, 8093, 8098, 8096, 8083–8092, 8099–8114, 3000 — **not** 8082 / 8094 / 8095 / 8097.

| In default `start_stack` | Gateway-routed but **not** auto-launched |
| --- | --- |
| ADM-01, IADM-01…08, CADM-01…06 & 08 (CADM-07 skip if missing), STM-01/04/06, ACD-01…10, Gateway, Next `:3000` | **ADM-02 :8082**, **STM-02 :8094**, **STM-03 :8095**, **STM-05 :8097** |

Operators must start STM-02/03/05 and ADM-02 manually for admissions/enrolment/guardian/legacy college-admin demos.

**Non-prod env defaults in script (DOCUMENTED):** `CAMPX_CADM07_ALLOWLIST=R04,R05,R08,R10,R31`; CADM-08 allowlist `R04,R05`; historySave/REAL_FLOWS/test fixture true for CADM-08.

## Supporting / empty platform trees (VERIFIED on JAVA)

| Path | State |
| --- | --- |
| `logger/` | Shared logging/security lib (pom + src) — used by gateway |
| `platform/*` | `common-library`, `config-server`, `discovery-server`, `security-library`, `shared-kernel` — **`.gitkeep` only** |
| `intelligence/` | **Absent** at tip |
| `mobile-app/` | `.gitkeep` only (no `mobile/` dir) |

## Duplicates / stubs

Legacy ADM-01/02 parallel to IADM/CADM; LPR `services/student-service` superseded by `student-services/student-service` on JAVA; CADM-07 start_stack block no-ops without classpath; empty exam/faculty/ai/communication/identity stubs.

## Gateway route table (VERIFIED excerpt from GatewayConfig.java)

- `/api/v1/iadm/01` → `http://localhost:8099/api/v1/iadm/01`
- `/api/v1/iadm/02` → `http://localhost:8100/api/v1/iadm/02`
- `/api/v1/iadm/03` → `http://localhost:8101/api/v1/iadm/03`
- `/api/v1/iadm/04` → `http://localhost:8102/api/v1/iadm/04`
- `/api/v1/iadm/05` → `http://localhost:8103/api/v1/iadm/05`
- `/api/v1/iadm/06` → `http://localhost:8104/api/v1/iadm/06`
- `/api/v1/iadm/07` → `http://localhost:8105/api/v1/iadm/07`
- `/api/v1/iadm/08` → `http://localhost:8106/api/v1/iadm/08`
- `/api/v1/cadm/01` → `http://localhost:8107/api/v1/cadm/01`
- `/api/v1/cadm/02` → `http://localhost:8108/api/v1/cadm/02`
- `/api/v1/cadm/03` → `http://localhost:8109/api/v1/cadm/03`
- `/api/v1/cadm/04` → `http://localhost:8110/api/v1/cadm/04`
- `/api/v1/cadm/05` → `http://localhost:8111/api/v1/cadm/05`
- `/api/v1/cadm/06` → `http://localhost:8112/api/v1/cadm/06`
- `/api/v1/cadm/07` → `http://localhost:8113/api/v1/cadm/07`
- `/api/v1/cadm/08` → `http://localhost:8114/api/v1/cadm/08`
- `/api/v1/admin/internal/delegations` → `http://localhost:8081/api/v1/admin/internal/delegations`
- `/api/v1/admin/internal/roles` → `http://localhost:8081/api/v1/admin/internal/roles`
- `/api/v1/admin/configuration` → `gone://iadm02-cutover-configuration`
- `/api/v1/admin/policies` → `gone://iadm02-cutover-policies`
- `/api/v1/admin/billing` → `gone://iadm04-cutover-billing`
- `/api/v1/admin/usage` → `gone://iadm04-cutover-usage`
- `/api/v1/admin` → `http://localhost:8081/api/v1/admin`
- `/api/v1/user/preferences` → `http://localhost:8081/api/v1/user/preferences`
- `/api/v1/user` → `http://localhost:8081/api/v1/user`
- `/api/v1/college-admin` → `http://localhost:8082/api/v1/college-admin`
- `/api/v1/courses/bulk/validate` → `http://localhost:8083/api/v1/courses/bulk/validate`
- `/api/v1/courses/bulk/import` → `http://localhost:8083/api/v1/courses/bulk/import`
- `/api/v1/academics/courses/bulk/validate` → `http://localhost:8083/api/v1/academics/courses/bulk/validate`
- `/api/v1/academics/courses/bulk/import` → `http://localhost:8083/api/v1/academics/courses/bulk/import`
- `/api/v1/courses` → `http://localhost:8083/api/v1/courses`
- `/api/v1/academics/courses` → `http://localhost:8083/api/v1/academics/courses`
- `/api/v1/curricula/metrics` → `http://localhost:8084/metrics`
- `/api/v1/curricula` → `http://localhost:8084/api/v1/curricula`
- `/api/v1/academics/curricula` → `http://localhost:8084/api/v1/academics/curricula`
- `/api/v1/active` → `http://localhost:8084/api/v1/curricula/active`
- `/api/v1/subjects/metrics` → `http://localhost:8085/metrics`
- `/api/v1/academics/subjects/metrics` → `http://localhost:8085/metrics`
- `/api/v1/subjects` → `http://localhost:8085/api/v1/subjects`
- `/api/v1/academics/subjects` → `http://localhost:8085/api/v1/academics/subjects`
- `/api/v1/batches/metrics` → `http://localhost:8086/metrics`
- `/api/v1/academics/batches/metrics` → `http://localhost:8086/metrics`
- `/api/v1/batches` → `http://localhost:8086/api/v1/academics/batches`
- `/api/v1/academics/batches` → `http://localhost:8086/api/v1/academics/batches`
- `/api/v1/timetables/metrics` → `http://localhost:8087/metrics`
- `/api/v1/academics/timetables/metrics` → `http://localhost:8087/metrics`
- `/api/v1/timetables` → `http://localhost:8087/api/v1/academics/timetables`
- `/api/v1/academics/timetables` → `http://localhost:8087/api/v1/academics/timetables`
- `/api/v1/export` → `http://localhost:8087/api/v1/academics/timetables/export`
- `/api/v1/attendance/metrics` → `http://localhost:8088/metrics`
- `/api/v1/academics/attendance/metrics` → `http://localhost:8088/metrics`
- `/api/v1/attendance` → `http://localhost:8088/api/v1/academics/attendance`
- `/api/v1/academics/attendance` → `http://localhost:8088/api/v1/academics/attendance`
- `/api/v1/calendars/metrics` → `http://localhost:8089/metrics`
- `/api/v1/academics/calendars/metrics` → `http://localhost:8089/metrics`
- `/api/v1/calendars` → `http://localhost:8089/api/v1/academics/calendars`
- `/api/v1/academics/calendars` → `http://localhost:8089/api/v1/academics/calendars`
- `/api/v1/terms` → `http://localhost:8089/api/v1/academics/terms`
- `/api/v1/academics/terms` → `http://localhost:8089/api/v1/academics/terms`
- `/api/v1/events` → `http://localhost:8089/api/v1/academics/events`
- `/api/v1/academics/events` → `http://localhost:8089/api/v1/academics/events`
- `/api/v1/resources/metrics` → `http://localhost:8090/metrics`
- `/api/v1/academics/resources/metrics` → `http://localhost:8090/metrics`
- `/api/v1/resources` → `http://localhost:8090/api/v1/academics/resources`
- `/api/v1/academics/resources` → `http://localhost:8090/api/v1/academics/resources`
- `/api/v1/versions` → `http://localhost:8090/api/v1/academics/versions`
- `/api/v1/academics/versions` → `http://localhost:8090/api/v1/academics/versions`
- `/api/v1/assessments/metrics` → `http://localhost:8091/metrics`
- `/api/v1/academics/assessments/metrics` → `http://localhost:8091/metrics`
- `/api/v1/assessments` → `http://localhost:8091/api/v1/academics/assessments`
- `/api/v1/academics/assessments` → `http://localhost:8091/api/v1/academics/assessments`
- `/api/v1/academics/analytics/metrics` → `http://localhost:8092/metrics`
- `/api/v1/analytics/metrics` → `http://localhost:8092/metrics`
- `/api/v1/academics/analytics` → `http://localhost:8092/api/v1/academics/analytics`
- `/api/v1/analytics/attendance` → `http://localhost:8092/api/v1/academics/analytics/attendance`
- `/api/v1/analytics/performance` → `http://localhost:8092/api/v1/academics/analytics/progression`
- `/api/v1/analytics/schedules` → `http://localhost:8092/api/v1/academics/analytics/timetable`
- `/api/v1/analytics/exports` → `http://localhost:8092/api/v1/academics/analytics/export`
- `/api/v1/analytics` → `http://localhost:8092/api/v1/academics/analytics`
- `/api/v1/dashboards` → `http://localhost:8092/api/v1/academics/analytics/dashboard`
- `/api/v1/kpis` → `http://localhost:8092/api/v1/academics/analytics/dashboard`
- `/api/v1/reports` → `http://localhost:8092/api/v1/academics/analytics/export`
- `/v1/institutes` → `http://localhost:8081/api/v1/admin/institutes`
- `/v1/platform-configs` → `gone://iadm02-cutover-configuration`
- `/v1/platform-roles` → `http://localhost:8081/api/v1/admin/roles`
- `/v1/billing-accounts` → `gone://iadm04-cutover-billing`
- `/v1/platform-audit-logs` → `http://localhost:8081/api/v1/admin/audit-logs`
- `/v1/onboard-tenant` → `http://localhost:8081/api/v1/admin/onboard-tenant`
- `/v1/tenants/onboard` → `http://localhost:8081/api/v1/admin/onboard-tenant`
- `/v1/college-profile` → `http://localhost:8082/api/v1/college-admin/profile`
- `/v1/departments` → `http://localhost:8082/api/v1/college-admin/departments`
- `/v1/programs` → `http://localhost:8082/api/v1/college-admin/programs`
- `/v1/college-configs` → `http://localhost:8082/api/v1/college-admin/settings`
- `/v1/imports` → `http://localhost:8082/api/v1/college-admin/imports`
- `/v1/documents` → `http://localhost:8082/api/v1/college-admin/documents`
- `/v1/college-workflows` → `http://localhost:8082/api/v1/college-admin/workflows`
- `/v1/batch-approvals` → `http://localhost:8082/api/v1/college-admin/workflows/batch-approvals`
- `/v1/college-approvals` → `http://localhost:8082/api/v1/college-admin/approvals`
- `/v1/college-roles` → `http://localhost:8082/api/v1/college-admin/roles`
- `/v1/college-permissions` → `http://localhost:8082/api/v1/college-admin/permissions`
- `/v1/college-audit-logs` → `http://localhost:8082/api/v1/college-admin/audit-logs`
- `/v1/courses` → `http://localhost:8083/api/v1/courses`
- `/v1/course-catalog` → `http://localhost:8083/api/v1/courses/catalog`
- `/v1/curricula` → `http://localhost:8084/api/v1/curricula`
- `/v1/curriculum-catalog` → `http://localhost:8084/api/v1/curricula/active`
- `/v1/subjects` → `http://localhost:8085/api/v1/subjects`
- `/v1/subject-catalog` → `http://localhost:8085/api/v1/academics/subjects/catalog`
- `/v1/batches` → `http://localhost:8086/api/v1/academics/batches`
- `/v1/batch-catalog` → `http://localhost:8086/api/v1/academics/batches`
- `/v1/timetables` → `http://localhost:8087/api/v1/academics/timetables`
- `/v1/timetable-catalog` → `http://localhost:8087/api/v1/academics/timetables`
- `/v1/attendance` → `http://localhost:8088/api/v1/academics/attendance`
- `/v1/attendance-sessions` → `http://localhost:8088/api/v1/academics/attendance/sessions`
- `/v1/attendance-summaries` → `http://localhost:8088/api/v1/academics/attendance/summaries`
- `/v1/attendance-reports` → `http://localhost:8088/api/v1/academics/attendance/report`
- `/v1/calendars` → `http://localhost:8089/api/v1/academics/calendars`
- `/v1/calendar-terms` → `http://localhost:8089/api/v1/academics/terms`
- `/v1/calendar-events` → `http://localhost:8089/api/v1/academics/events`
- `/v1/calendar-catalog` → `http://localhost:8089/api/v1/academics/calendars`
- `/v1/resources` → `http://localhost:8090/api/v1/academics/resources`
- `/v1/resource-catalog` → `http://localhost:8090/api/v1/academics/resources`
- `/v1/resource-versions` → `http://localhost:8090/api/v1/academics/versions`
- `/v1/assessments` → `http://localhost:8091/api/v1/academics/assessments`
- `/v1/assessment-catalog` → `http://localhost:8091/api/v1/academics/assessments`
- `/v1/assessment-mappings` → `http://localhost:8091/api/v1/academics/assessments`
- `/v1/analytics` → `http://localhost:8092/api/v1/academics/analytics`
- `/v1/dashboards` → `http://localhost:8092/api/v1/academics/analytics/dashboard`
- `/v1/reports` → `http://localhost:8092/api/v1/academics/analytics/export`
- `/v1/kpis` → `http://localhost:8092/api/v1/academics/analytics/dashboard`
- `/api/v1/students` → `http://localhost:8093/api/v1/students`
- `/v1/students` → `http://localhost:8093/api/v1/students`
- `/v1/student-roster` → `http://localhost:8093/api/v1/students`
- `/api/v1/admissions` → `http://localhost:8094/api/v1/admissions`
- `/v1/admissions` → `http://localhost:8094/api/v1/admissions`
- `/api/v1/applications` → `http://localhost:8094/api/v1/admissions/applications`
- `/v1/applications` → `http://localhost:8094/api/v1/admissions/applications`
- `/api/v1/enrollment` → `http://localhost:8095/api/v1/enrollment`
- `/v1/enrollment` → `http://localhost:8095/api/v1/enrollment`
- `/api/v1/lifecycle` → `http://127.0.0.1:8096/api/v1/lifecycle`
- `/v1/lifecycle` → `http://127.0.0.1:8096/api/v1/lifecycle`
- `/api/v1/guardians` → `http://localhost:8097/api/v1/guardians`
- `/v1/guardians` → `http://localhost:8097/api/v1/guardians`
- `/api/v1/documents` → `http://127.0.0.1:8098/api/v1/documents`
- `this.routeTable.put(pathPrefix, targetBaseUrl);`

---

## V2.2 Update — HRMS Wave (`HRM-01`–`HRM-04`) Java Services & Gateway Routes

| Service | Port | Gateway Prefix | Rate Limiter / Key Auth | OpenAPI Spec |
|---|---:|---|---|---|
| `hrm-01-employee-info-service` | `8115` | `/api/v1/hrm/01` | HMAC (`GatewayHmacVerifier`) | `services/hrm-services/hrm-01-employee-info-service/openapi.yaml` |
| `hrm-02-leave-management-service` | `8116` | `/api/v1/hrm/02` | HMAC + `hrm02-bulk` | `services/hrm-services/hrm-02-leave-management-service/openapi.yaml` |
| `hrm-03-attendance-service` | `8117` | `/api/v1/hrm/03` | Dual-secret HMAC + `hrm03-bulk` | `services/hrm-services/hrm-03-attendance-service/openapi.yaml` |
| `hrm-04-performance-service` | `8118` | `/api/v1/hrm/04` | Dual-secret HMAC + `R04` deny | `services/hrm-services/hrm-04-performance-service/openapi.yaml` |
