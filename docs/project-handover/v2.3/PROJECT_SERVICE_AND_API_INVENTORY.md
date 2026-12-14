# CampXSync Service & API Gateway Inventory (V2.3)

- **Inspection date:** `2026-12-14`
- **Live `services/` Scan:** `47` service directories
- **Live `GatewayConfig.java` Scan:** `97` distinct `/api/v1/*` route prefixes
- **Live `GatewayRateLimiter.java` Scan:** `14` rate-limiter groups

---

## 1. Pre-Registry / Reserved Services (from `HANDOVER_NOTES.md`)
| Code | Name | Status | Port & Prefix | Planned UI Routes | Notes |
|---|---|---|---|---|---|
| `HRM-08` | HR Analytics & Reports | **Gate G0 Complete / G3 SQL Drafted (PAUSED)** | `:8122` (`/api/v1/hrm/08/*`, `hrm08` 60/min, `hrm08-export` 10/min) | `/my/analytics`, `/college/hr-analytics/overview`, `/college/hr-analytics/reports`, `/college/hr-analytics/admin` | `53` stories (`48` MVP / `5` HELD; `US-051` G0 done); `STEP0_INVENTORY_REPORT.md` complete; 2 G3 SQL migrations drafted on disk (NOT APPLIED TO DEV); `0/14` canonical `hrm08.*` keys live yet (`iam.api_clients` per-client `R27` isolation & `R05` institution vs. single-college scope confirmed in G0). |

---

---

## 2. Live `services/` Directory Inventory (47 Directories)

| Domain Folder | Service Directory | Relative Path | `pom.xml` | Main `.java` | Test `.java` |
|---|---|---|---:|---:|---:|
| `academic-services` | `academic-calendar-service` | `services/academic-services/academic-calendar-service` | YES | 32 | 5 |
| `academic-services` | `assessment-mapping-service` | `services/academic-services/assessment-mapping-service` | YES | 38 | 4 |
| `academic-services` | `batch-management-service` | `services/academic-services/batch-management-service` | YES | 30 | 7 |
| `academic-services` | `course-management-service` | `services/academic-services/course-management-service` | YES | 24 | 15 |
| `academic-services` | `curriculum-service` | `services/academic-services/curriculum-service` | YES | 32 | 6 |
| `academic-services` | `subject-management-service` | `services/academic-services/subject-management-service` | YES | 34 | 5 |
| `academic-services` | `timetable-management-service` | `services/academic-services/timetable-management-service` | YES | 46 | 10 |
| `administration-services` | `cadm-01-college-profile-service` | `services/administration-services/cadm-01-college-profile-service` | YES | 20 | 9 |
| `administration-services` | `cadm-02-user-management-service` | `services/administration-services/cadm-02-user-management-service` | YES | 35 | 25 |
| `administration-services` | `cadm-03-roles-access-service` | `services/administration-services/cadm-03-roles-access-service` | YES | 22 | 12 |
| `administration-services` | `cadm-04-directory-service` | `services/administration-services/cadm-04-directory-service` | YES | 27 | 7 |
| `administration-services` | `cadm-05-campus-resources-service` | `services/administration-services/cadm-05-campus-resources-service` | YES | 20 | 4 |
| `administration-services` | `cadm-06-reporting-service` | `services/administration-services/cadm-06-reporting-service` | YES | 27 | 5 |
| `administration-services` | `cadm-07-audit-compliance-service` | `services/administration-services/cadm-07-audit-compliance-service` | YES | 28 | 6 |
| `administration-services` | `cadm-08-integration-service` | `services/administration-services/cadm-08-integration-service` | YES | 28 | 6 |
| `administration-services` | `college-admin-service` | `services/administration-services/college-admin-service` | YES | 39 | 19 |
| `administration-services` | `iadm-01-tenant-lifecycle-service` | `services/administration-services/iadm-01-tenant-lifecycle-service` | YES | 25 | 1 |
| `administration-services` | `iadm-02-platform-config-service` | `services/administration-services/iadm-02-platform-config-service` | YES | 17 | 4 |
| `administration-services` | `iadm-03-identity-access-service` | `services/administration-services/iadm-03-identity-access-service` | YES | 35 | 10 |
| `administration-services` | `iadm-04-billing-entitlements-service` | `services/administration-services/iadm-04-billing-entitlements-service` | YES | 25 | 5 |
| `administration-services` | `iadm-05-data-governance-service` | `services/administration-services/iadm-05-data-governance-service` | YES | 20 | 3 |
| `administration-services` | `iadm-06-platform-analytics-service` | `services/administration-services/iadm-06-platform-analytics-service` | YES | 21 | 3 |
| `administration-services` | `iadm-07-security-compliance-service` | `services/administration-services/iadm-07-security-compliance-service` | YES | 20 | 5 |
| `administration-services` | `iadm-08-audit-health-ops-service` | `services/administration-services/iadm-08-audit-health-ops-service` | YES | 22 | 5 |
| `administration-services` | `institute-admin-service` | `services/administration-services/institute-admin-service` | YES | 131 | 68 |
| `ai-services` | `ai-service` | `services/ai-services/ai-service` | NO | 0 | 0 |
| `analytics-services` | `analytics-service` | `services/analytics-services/analytics-service` | YES | 18 | 5 |
| `attendance-services` | `attendance-service` | `services/attendance-services/attendance-service` | YES | 40 | 8 |
| `communication-services` | `notification-service` | `services/communication-services/notification-service` | NO | 0 | 0 |
| `examination-services` | `examination-service` | `services/examination-services/examination-service` | NO | 0 | 0 |
| `faculty-services` | `faculty-service` | `services/faculty-services/faculty-service` | NO | 0 | 0 |
| `hrm-services` | `hrm-01-employee-info-service` | `services/hrm-services/hrm-01-employee-info-service` | YES | 9 | 2 |
| `hrm-services` | `hrm-02-leave-management-service` | `services/hrm-services/hrm-02-leave-management-service` | YES | 11 | 4 |
| `hrm-services` | `hrm-03-attendance-service` | `services/hrm-services/hrm-03-attendance-service` | YES | 13 | 4 |
| `hrm-services` | `hrm-04-performance-service` | `services/hrm-services/hrm-04-performance-service` | YES | 13 | 3 |
| `hrm-services` | `hrm-05-payroll-fixation-service` | `services/hrm-services/hrm-05-payroll-fixation-service` | YES | 11 | 4 |
| `hrm-services` | `hrm-06-recruitment-onboarding-service` | `services/hrm-services/hrm-06-recruitment-onboarding-service` | YES | 12 | 3 |
| `hrm-services` | `hrm-07-exit-management-service` | `services/hrm-services/hrm-07-exit-management-service` | YES | 16 | 5 |
| `hrm-services` | `hrm-08-hr-analytics-service` | `services/hrm-services/hrm-08-hr-analytics-service` | YES | 12 | 2 |
| `identity-services` | `identity-service` | `services/identity-services/identity-service` | NO | 0 | 0 |
| `lms-services` | `learning-resource-service` | `services/lms-services/learning-resource-service` | YES | 38 | 5 |
| `student-services` | `admissions-service` | `services/student-services/admissions-service` | YES | 99 | 12 |
| `student-services` | `document-service` | `services/student-services/document-service` | YES | 29 | 8 |
| `student-services` | `enrollment-service` | `services/student-services/enrollment-service` | YES | 18 | 6 |
| `student-services` | `guardian-service` | `services/student-services/guardian-service` | YES | 18 | 4 |
| `student-services` | `lifecycle-service` | `services/student-services/lifecycle-service` | YES | 21 | 5 |
| `student-services` | `student-service` | `services/student-services/student-service` | YES | 84 | 37 |

---

## 3. Live `GatewayConfig.java` Route Prefixes (97 Prefixes)

| Gateway Prefix | Target Port / Env | Source Line |
|---|---|---|
| `/api/v1/iadm/01` | `:8099` | `GatewayConfig.java:L55` |
| `/api/v1/iadm/02` | `:8099` | `GatewayConfig.java:L57` |
| `/api/v1/iadm/03` | `:8100` | `GatewayConfig.java:L59` |
| `/api/v1/iadm/04` | `:8101` | `GatewayConfig.java:L61` |
| `/api/v1/iadm/05` | `:8102` | `GatewayConfig.java:L63` |
| `/api/v1/iadm/06` | `:8103` | `GatewayConfig.java:L65` |
| `/api/v1/iadm/07` | `:8104` | `GatewayConfig.java:L67` |
| `/api/v1/iadm/08` | `:8105` | `GatewayConfig.java:L69` |
| `/api/v1/cadm/01` | `:8106` | `GatewayConfig.java:L71` |
| `/api/v1/cadm/02` | `:8107` | `GatewayConfig.java:L73` |
| `/api/v1/cadm/03` | `:8108` | `GatewayConfig.java:L75` |
| `/api/v1/cadm/04` | `:8109` | `GatewayConfig.java:L77` |
| `/api/v1/cadm/05` | `:8110` | `GatewayConfig.java:L79` |
| `/api/v1/cadm/06` | `:8111` | `GatewayConfig.java:L81` |
| `/api/v1/cadm/07` | `:8112` | `GatewayConfig.java:L83` |
| `/api/v1/cadm/08` | `:8113` | `GatewayConfig.java:L85` |
| `/api/v1/hrm/01` | `:8114` | `GatewayConfig.java:L87` |
| `/api/v1/hrm/02` | `:8115` | `GatewayConfig.java:L89` |
| `/api/v1/hrm/03` | `:8116` | `GatewayConfig.java:L91` |
| `/api/v1/hrm/04` | `:8117` | `GatewayConfig.java:L93` |
| `/api/v1/hrm/05` | `:8118` | `GatewayConfig.java:L95` |
| `/api/v1/hrm/06` | `:8119` | `GatewayConfig.java:L97` |
| `/api/v1/hrm/07` | `:8120` | `GatewayConfig.java:L99` |
| `/api/v1/hrm/08` | `:8121` | `GatewayConfig.java:L101` |
| `/api/v1/admin/internal/delegations` | `:8122` | `GatewayConfig.java:L102` |
| `/api/v1/admin/internal/roles` | `:8081` | `GatewayConfig.java:L104` |
| `/api/v1/admin/configuration` | `env/config` | `GatewayConfig.java:L108` |
| `/api/v1/admin/policies` | `:8081` | `GatewayConfig.java:L109` |
| `/api/v1/admin/billing` | `:8081` | `GatewayConfig.java:L111` |
| `/api/v1/admin/usage` | `:8081` | `GatewayConfig.java:L112` |
| `/api/v1/admin` | `:8081` | `GatewayConfig.java:L113` |
| `/api/v1/user/preferences` | `:8081` | `GatewayConfig.java:L114` |
| `/api/v1/user` | `:8081` | `GatewayConfig.java:L115` |
| `/api/v1/college-admin` | `:8081` | `GatewayConfig.java:L116` |
| `/api/v1/courses/bulk/validate` | `:8083` | `GatewayConfig.java:L120` |
| `/api/v1/courses/bulk/import` | `:8083` | `GatewayConfig.java:L121` |
| `/api/v1/academics/courses/bulk/validate` | `:8083` | `GatewayConfig.java:L122` |
| `/api/v1/academics/courses/bulk/import` | `:8083` | `GatewayConfig.java:L123` |
| `/api/v1/courses` | `:8083` | `GatewayConfig.java:L124` |
| `/api/v1/academics/courses` | `:8083` | `GatewayConfig.java:L125` |
| `/api/v1/curricula/metrics` | `:8084` | `GatewayConfig.java:L128` |
| `/api/v1/curricula` | `:8084` | `GatewayConfig.java:L129` |
| `/api/v1/academics/curricula` | `:8084` | `GatewayConfig.java:L130` |
| `/api/v1/active` | `:8084` | `GatewayConfig.java:L131` |
| `/api/v1/subjects/metrics` | `:8085` | `GatewayConfig.java:L134` |
| `/api/v1/academics/subjects/metrics` | `:8085` | `GatewayConfig.java:L135` |
| `/api/v1/subjects` | `:8085` | `GatewayConfig.java:L136` |
| `/api/v1/academics/subjects` | `:8085` | `GatewayConfig.java:L137` |
| `/api/v1/batches/metrics` | `:8086` | `GatewayConfig.java:L140` |
| `/api/v1/academics/batches/metrics` | `:8086` | `GatewayConfig.java:L141` |
| `/api/v1/batches` | `:8086` | `GatewayConfig.java:L142` |
| `/api/v1/academics/batches` | `:8086` | `GatewayConfig.java:L143` |
| `/api/v1/timetables/metrics` | `:8087` | `GatewayConfig.java:L146` |
| `/api/v1/academics/timetables/metrics` | `:8087` | `GatewayConfig.java:L147` |
| `/api/v1/timetables` | `:8087` | `GatewayConfig.java:L148` |
| `/api/v1/academics/timetables` | `:8087` | `GatewayConfig.java:L149` |
| `/api/v1/export` | `:8087` | `GatewayConfig.java:L150` |
| `/api/v1/attendance/metrics` | `:8088` | `GatewayConfig.java:L153` |
| `/api/v1/academics/attendance/metrics` | `:8088` | `GatewayConfig.java:L154` |
| `/api/v1/attendance` | `:8088` | `GatewayConfig.java:L155` |
| `/api/v1/academics/attendance` | `:8088` | `GatewayConfig.java:L156` |
| `/api/v1/calendars/metrics` | `:8089` | `GatewayConfig.java:L159` |
| `/api/v1/academics/calendars/metrics` | `:8089` | `GatewayConfig.java:L160` |
| `/api/v1/calendars` | `:8089` | `GatewayConfig.java:L161` |
| `/api/v1/academics/calendars` | `:8089` | `GatewayConfig.java:L162` |
| `/api/v1/terms` | `:8089` | `GatewayConfig.java:L163` |
| `/api/v1/academics/terms` | `:8089` | `GatewayConfig.java:L164` |
| `/api/v1/events` | `:8089` | `GatewayConfig.java:L165` |
| `/api/v1/academics/events` | `:8089` | `GatewayConfig.java:L166` |
| `/api/v1/resources/metrics` | `:8090` | `GatewayConfig.java:L169` |
| `/api/v1/academics/resources/metrics` | `:8090` | `GatewayConfig.java:L170` |
| `/api/v1/resources` | `:8090` | `GatewayConfig.java:L171` |
| `/api/v1/academics/resources` | `:8090` | `GatewayConfig.java:L172` |
| `/api/v1/versions` | `:8090` | `GatewayConfig.java:L173` |
| `/api/v1/academics/versions` | `:8090` | `GatewayConfig.java:L174` |
| `/api/v1/assessments/metrics` | `:8091` | `GatewayConfig.java:L177` |
| `/api/v1/academics/assessments/metrics` | `:8091` | `GatewayConfig.java:L178` |
| `/api/v1/assessments` | `:8091` | `GatewayConfig.java:L179` |
| `/api/v1/academics/assessments` | `:8091` | `GatewayConfig.java:L180` |
| `/api/v1/academics/analytics/metrics` | `:8092` | `GatewayConfig.java:L183` |
| `/api/v1/analytics/metrics` | `:8092` | `GatewayConfig.java:L184` |
| `/api/v1/academics/analytics` | `:8092` | `GatewayConfig.java:L185` |
| `/api/v1/analytics/attendance` | `:8092` | `GatewayConfig.java:L186` |
| `/api/v1/analytics/performance` | `:8092` | `GatewayConfig.java:L187` |
| `/api/v1/analytics/schedules` | `:8092` | `GatewayConfig.java:L188` |
| `/api/v1/analytics/exports` | `:8092` | `GatewayConfig.java:L189` |
| `/api/v1/analytics` | `:8092` | `GatewayConfig.java:L190` |
| `/api/v1/dashboards` | `:8092` | `GatewayConfig.java:L191` |
| `/api/v1/kpis` | `:8092` | `GatewayConfig.java:L192` |
| `/api/v1/reports` | `:8092` | `GatewayConfig.java:L193` |
| `/api/v1/students` | `:8093` | `GatewayConfig.java:L267` |
| `/api/v1/admissions` | `:8094` | `GatewayConfig.java:L272` |
| `/api/v1/applications` | `:8094` | `GatewayConfig.java:L274` |
| `/api/v1/enrollment` | `:8095` | `GatewayConfig.java:L278` |
| `/api/v1/lifecycle` | `:8096` | `GatewayConfig.java:L282` |
| `/api/v1/guardians` | `:8097` | `GatewayConfig.java:L286` |
| `/api/v1/documents` | `:8098` | `GatewayConfig.java:L290` |

---

## 4. Live `GatewayRateLimiter.java` Groups (14 Groups)

| Rate-Limiter Group | Java Constant | Default Limit / Burst |
|---|---|---|
| `acd01-bulk` | `GROUP_ACD01_BULK` | 6/window, burst 2 |
| `cadm08-import` | `GROUP_CADM08_IMPORT` | 10/window, burst 3 |
| `cadm08-export` | `GROUP_CADM08_EXPORT` | 10/window, burst 3 |
| `cadm08-connection-test` | `GROUP_CADM08_CONNECTION_TEST` | 20/window, burst 5 |
| `timetable-bulk` | `GROUP_TIMETABLE_BULK` | 10/window, burst 3 |
| `hrm02-bulk` | `GROUP_HRM02_BULK` | 10/window, burst 3 |
| `hrm03-bulk` | `GROUP_HRM03_BULK` | configured via env/default |
| `hrm05` | `GROUP_HRM05` | 60/window, burst 20 |
| `hrm06-public` | `GROUP_HRM06_PUBLIC` | 30/window, burst 10 |
| `hrm06-internal` | `GROUP_HRM06_INTERNAL` | 60/window, burst 20 |
| `hrm07` | `GROUP_HRM07` | 60/window, burst 20 |
| `hrm07-verify` | `GROUP_HRM07_VERIFY` | 15/window, burst 5 |
| `hrm08` | `GROUP_HRM08` | 60/window, burst 20 |
| `hrm08-export` | `GROUP_HRM08_EXPORT` | 10/window, burst 3 |
