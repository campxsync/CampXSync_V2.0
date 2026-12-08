# Project Module Implementation Register

**Primary evidence tip:** `origin/feature/java-backend-integration` @ `b7822ca19ccaaafce322b71c1270f1bba1878ebb`  
**Registry source:** `docs/MODULE_STATUS_REGISTRY.csv` (REPORTED; overlaid where source conflicts)  
**Suite re-execution this audit:** none → no **TEST-VERIFIED** rows

## Platform catalogue (registry rows)

| Code | Name | Registry status (+ audit overlay) | Evidence class | What exists (abbrev) | Known gaps (abbrev) |
| --- | --- | --- | --- | --- | --- |
| IADM-01 | Institute & Tenant Lifecycle | Demo-verified | REPORTED | Service :8099 (/api/v1/iadm/01/*: /institutes, /onboarding, /suspend, /reactivate); UI /platform/institutes, /platform/institutes/new, /platform/institutes/[id]; tables core.tenants, core.colleges, plat.institute_lifecyc | 1 unit test class; verify full live demo coverage if needed |
| IADM-02 | Platform Configuration | Demo-verified | REPORTED | Service :8100 (/api/v1/iadm/02/*: /configurations, /catalogue, /definitions, /drafts, /versions, /policies, /delegations); UI /platform/configuration/*; tables cfg.catalog, cfg.draft, cfg.policy, cfg.delegation | None noted in code scan |
| IADM-03 | Identity & Access Governance | Demo-verified | REPORTED | Service :8101 (/api/v1/iadm/03/*: /register, /holders, /matrix, /requests, /reviews, /delegations); UI /platform/identity/*, /institution/access/*; tables iam.* + plat.iadm03_* | Legacy v14 catalog changes noted in v2 evidence |
| IADM-04 | Subscription Billing & Entitlements | Demo-verified | REPORTED | Service :8102 (/api/v1/iadm/04/*: /plans, /feature-flags, /subscriptions, /entitlements/check, /access-gate, /invoices); UI /platform/billing, /institution/billing; tables billing.*, plat.plans | None noted in code scan |
| IADM-05 | Data Governance & Privacy | Demo-verified | REPORTED | Service :8103 (/api/v1/iadm/05/*: /classifications, /retention-rules, /privacy-policies, /requests, /exports, /erasures, /sharing); UI /platform/governance/*, /institution/governance; tables gov.* | None noted in code scan |
| IADM-06 | Platform Analytics & Usage Insights | Demo-verified | REPORTED | Service :8104 (/api/v1/iadm/06/*: /catalogue, /overview/platform, /overview/institute, /comparison, /trends, /exports); UI /platform/analytics/*, /institution/analytics | None noted in code scan |
| IADM-07 | Security & Compliance Governance | Demo-verified | REPORTED | Service :8105 (/api/v1/iadm/07/*: /posture/overview, /standards, /findings, /risks, /alerts, /signals/denials, /exceptions, /controls); UI /platform/security/*, /institution/security; tables sec.* | None noted in code scan |
| IADM-08 | Audit Health & Operations Oversight | Demo-verified | REPORTED | Service :8106 (/api/v1/iadm/08/*: /health/targets, /health/overview, /audit/search, /alerts, /iadm07/evidence, /sla); UI /platform/audit, /platform/operations; tables audit.events, audit.log_event | CADM03_* verified in /platform/operations audit search (50 rows) |
| CADM-01 | College Profile & Configuration | Demo-verified | REPORTED | Service :8107 (/api/v1/cadm/01/*: /overview, /profile, /effective-config, /colleges, /history, /save, /settings); UI /college/profile; tables cadm01.profile, cadm01.config, cadm01.history, core.colleges | Stitch side-by-side & Force RLS reports in docs/cadm/cadm-01/ |
| CADM-02 | College User Management | Demo-verified | REPORTED | Service :8108 (/api/v1/cadm/02/*: /overview, /users, /invite, /deactivate, /reactivate, /action, /history); UI /college/users/*; tables cadm02.users, cadm02.history, iam.user_profiles, iam.role_assignments | 7 partial stories blocked on Academic Modules D-02/R08 seed |
| CADM-03 | College Roles & Access | Demo-verified | REPORTED | Service :8109 (/api/v1/cadm/03/*: /overview, /catalogue, /assignments, /requests, /approvals, /delegations, /audit, /effective); UI /college/access/*; tables cadm03.*, iam.role_assignments, audit.events | 41 Demo-verified / 1 Test-verified (US-028); Release 2 items in CARRY_OVER_REGISTER.md |
| CADM-04 | Student & Faculty Administrative Directory | Built in DEV | REPORTED | Service :8110 (/api/v1/cadm/04/*); UI /college/directory/*; tables cadm04.* (FORCE RLS); audit.log_event; 29 Demo-verified / 5 Screen-ready / 7 API-ready / 7 Partial / 5 HELD | HRM-01 not running (3 HELD); CO-03 intake HELD (1 HELD); US-032 HELD (1 HELD); Gateway rate-limit absent (Partial); R10 assigned-classes contract absent (Partial); R08 resolved dep |
| CADM-05 | Campus Resources & Operations | Built in DEV | REPORTED | Service :8111 (/api/v1/cadm/05/*); UI /college/resources/*; IADM-01 (:8099) /campuses contract; 28 Demo-verified / 5 Partial / 3 HELD | Room-owning service contract absent (US-011/013 HELD, US-014/016 Partial); no DECOMMISSIONED status (US-020 HELD); no operational availability field (US-018 Partial); Gateway rate- |
| CADM-06 | Reporting & Analytics | Built in DEV | REPORTED | Service :8112 (/api/v1/cadm/06/*); UI /college/reports; BFF /api/college/reports; schema cadm06 (2 metadata-only tables, FORCE RLS); audit.log_event; real catalogue ships empty + isolated synthetic fixture | CR-01/02/03 HELD (US-036..038); IADM-05 EXPORT policy absent (US-039..040); Gateway rate-limit absent (US-028 Partial); 8 denied personas absent from .env.audit (US-012 Partial); A |
| CADM-07 | Audit & Compliance | Built in DEV (constrained V1) **CONFLICTING:** registry Built-in-DEV but service/UI/BUILD_REPORT ABSENT (VERIFIED). | REPORTED | Service :8113 (/api/v1/cadm/07); UI /college/audit-compliance; BFF /api/college/audit-compliance; additive cadm07.* keys; empty-default CAMPX_CADM07_ALLOWLIST; no durable cadm07 store; fixture CADM07_TEST_SYNTHETIC_*; CC | US-031..037 + US-028 HELD; Blueprint V1.1/Change-log files NOT FOUND; Gateway limiter carry-over; missing DEV personas for some denials |
| CADM-08 | Integration & Data Sync | Built in DEV (first real integration live in non-prod) | REPORTED | Service :8114 (/api/v1/cadm/08); UI /college/integrations; REAL_FLOWS ON in non-prod start_stack / OFF code-default; historySave ON non-prod; allowlist R04,R05 non-prod; first real integration ACD01_COURSE_CATALOGUE_IMPO | Story classes: Demo-verified 13 / API-ready 39 / Partial 4 / HELD 7; remaining owner: rate/burst confirm, retention, scanner for file types, secret facility, export path, RBAC matr |
| CADM-09 | College Operations Module 09 (unassigned) | Not started Empty/unassigned — **NOT STARTED** (VERIFIED). | REPORTED | No service / frontend / story CSV in repo | Not started |
| STM-01 | Student Core Profile & Registry | Demo-verified | REPORTED | Service :8093 (/api/v1/students/*); UI /college/students, /student; tables stu.students, core.persons, core.addresses, core.person_identifiers | Shared host for STM-07..10 endpoints |
| STM-02 | Admissions & Application Management | Built in DEV | REPORTED | Service :8094 (/api/v1/admissions/*, /api/v1/applications/*); UI /college/admissions/*, /student/admissions; tables stu.applications, stu.admission_intakes, stu.admission_offers, stu.admission_decisions | Not included in start_stack.ps1 default startup |
| STM-03 | Student Enrolment & Registration | Demo-verified | REPORTED | Service :8095 (/api/v1/enrollment/*); UI /college/enrollment, /student/enrollment; tables stu.enrolments, stu.enrolment_courses, stu.enrolment_sections, stu.section_waitlist | Not included in start_stack.ps1 default startup |
| STM-04 | Student Lifecycle Management | Demo-verified | REPORTED | Service :8096 (/api/v1/lifecycle/*); UI /college/lifecycle, /faculty/advisees, /student/lifecycle; tables stu.lifecycle_status, stu.lifecycle_history, stu.lifecycle_requests, stu.graduation_records | None noted in code scan |
| STM-05 | Guardian & Relationships | Demo-verified | REPORTED | Service :8097 (/api/v1/guardians/*); UI /college/guardians, /guardian/linked-views, /student/guardians; tables stu.guardianships, core.person_emergency_contacts | Not included in start_stack.ps1 default startup |
| STM-06 | Student Documents | Demo-verified | REPORTED | Service :8098 (/api/v1/documents/*); UI /college/documents, /student/documents; tables stu.document_* | None noted in code scan |
| STM-07 | Student Account Provisioning | Built in DEV | REPORTED | Hosted in student-service :8093 (/api/v1/students/account-role-audit); UI /college/account-provisioning; table stu.account_provisioning_requests | Shared inside student-service |
| STM-08 | Student Academic History | Built in DEV | REPORTED | Hosted in student-service :8093; tables stu.students, acd.batch_students | Shared inside student-service |
| STM-09 | Student Service Requests | Built in DEV | REPORTED | Hosted in student-service :8093; UI /student/corrections | Shared inside student-service |
| STM-10 | Student Portal & Experience | Demo-verified | REPORTED | Hosted in student-service :8093; UI /student, /student/address, /student/timetable; table stu.student_portal_preferences | Shared inside student-service |
| ACD-01 | Course Management | Built in DEV (bulk-import contract published; CADM-08 consumer live non-prod) | REPORTED | Service :8083; bulk validate POST /api/v1/courses/bulk/validate + commit POST /api/v1/courses/bulk/import; OpenAPI published; Gateway explicit routes; acd03.write gate; Idempotency-Key; shared audit COURSE_BULK_IMPORT; D | Gateway rate-limit group acd01-bulk built/verified in DEV; CADM-08 course-import adapter live in non-prod (Prompt 7); maxRows/maxBodyBytes agent defaults pending owner; R04 lacks a |
| ACD-02 | Curriculum Management | Built in DEV **CONFLICTING gap text:** registry says no `/college/curricula` UI, but `page.tsx` **EXISTS** on JAVA tip (VERIFIED). | REPORTED | Service :8084; UI `/college/curricula` (VERIFIED) | Registry gap row stale; ops depth NOT VERIFIED |
| ACD-03 | Subject Management | Built in DEV **CONFLICTING:** registry “no `/college/subjects`” vs page **EXISTS** (VERIFIED). | REPORTED | Service :8085; UI `/college/subjects` (VERIFIED) | Registry gap row stale |
| ACD-04 | Batch Management | Built in DEV | REPORTED | Service :8086; UI `/college/batches` | None noted in code scan |
| ACD-05 | Timetable Management | Built in DEV | REPORTED | Service :8087; UI college/faculty/student timetable | None noted in code scan |
| ACD-06 | Attendance Management | Built in DEV | REPORTED | Service :8088; UI college/faculty attendance | Residual report `@/lib/db` PARTIAL |
| ACD-07 | Academic Calendar | Built in DEV **CONFLICTING:** registry “no calendars UI”; JAVA has `/college/academic-calendar` (VERIFIED). | REPORTED | Service :8089; UI `/college/academic-calendar` | Registry gap naming mismatch |
| ACD-08 | Learning Resources | Built in DEV **CONFLICTING:** registry “no `/college/resources`” conflates CADM-05; ACD-08 UI is `/college/learning-resources` (VERIFIED). | REPORTED | Service :8090; UI `/college/learning-resources` | Do not confuse with CADM-05 `/college/resources` |
| ACD-09 | Assessment Mapping | Built in DEV **CONFLICTING:** registry “no `/college/assessments`” vs page **EXISTS** (VERIFIED). | REPORTED | Service :8091; UI `/college/assessments` | Registry gap row stale |
| ACD-10 | Academic Reporting & Analytics | Built in DEV | REPORTED | Service :8092 (/api/v1/analytics/*, /api/v1/dashboards, /api/v1/kpis, /api/v1/reports); tables acd.*, stu.students | None noted in code scan |
| ADM-01 | Institute Admin (Legacy/Shared IAM) | Built in DEV | REPORTED | Service :8081 (/api/v1/admin/*, /api/v1/user/*); tables iam.*, plat.*, core.* | Being retired per-domain (IADM-02/04 routes return 410 Gone) |
| ADM-02 | College Admin (Legacy) | Built in DEV | REPORTED | Service :8082 (/api/v1/college-admin/*); UI /college/departments, /college/faculty | **Not launched by `start_stack.ps1`** (gateway still routes); coexists with CADM-01..03 |
| API-GATEWAY | API Gateway | Built in DEV (data-movement rate limiter verified) | REPORTED | Service :8080; JWT+HMAC; token-bucket limiter after auth; groups acd01-bulk cadm08-import cadm08-export cadm08-connection-test (data-movement fail-closed) + legacy cadm01-08 desk; per-instance memory store | Per-instance only (no shared store); owner confirm of rate/burst defaults; CADM-08 REAL_FLOWS on in non-prod after limiter verify; 2 pre-existing Gateway suite fails unrelated |
| AI-01 | AI Service | Not started Empty/unassigned — **NOT STARTED** (VERIFIED). | REPORTED | Empty service directory (0 Java files) | Not started |
| COMM-01 | Notification Service | Not started Empty/unassigned — **NOT STARTED** (VERIFIED). | REPORTED | Empty service directory (0 Java files) | Not started |
| EXAM-01 | Examination Service | Not started Empty/unassigned — **NOT STARTED** (VERIFIED). | REPORTED | Empty service directory (0 Java files) | Not started |
| FAC-01 | Faculty Service | Not started Empty/unassigned — **NOT STARTED** (VERIFIED). | REPORTED | Empty service directory (0 Java files) | Not started |
| IDN-01 | Identity Service (Legacy placeholder) | Not started Empty/unassigned — **NOT STARTED** (VERIFIED). | REPORTED | Empty service directory (0 Java files) | Not started |

## Domains beyond registry CSV

| Area | Evidence | JAVA tip | Status |
| --- | --- | --- | --- |
| FIN | Schemas `fin`,`tax`,`bud`,`pay` in Scripts_V3.0 | No finance service | Schema DOCUMENTED; runtime **NOT STARTED** |
| EXM | Schema `exm`; `examination-services/.../.gitkeep` | Empty | **NOT STARTED** |
| HRMS | Schema `hrm`; FAC-01 stub; CADM-04 HRM fail-closed | Residual FE `@/lib/db` faculty paths | **PARTIAL / BLOCKED** |
| CAM | Schema `cam`; communication-services empty | **NOT STARTED** |
| OBE | Schema `obe` | No service found | Schema only |
| Intelligence Layer | AGENTS.md contracts | Often `liveEndpoint=false` | **NOT VERIFIED** live |
| Mobile | Architecture requirement | `mobile-app/.gitkeep` | **NOT STARTED** |
| Legacy ADM-01/02 | Registry Built in DEV | :8081 / :8082 services | Coexists with IADM/CADM |

## Dimension summary by family

| Family | Design | FE | BE | DB | Integration | AuthZ | Auto tests | E2E | Ops |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| IADM-01…08 | DOCUMENTED | VERIFIED | VERIFIED :8099–8106 | Migrations REPORTED | Gateway VERIFIED | REPORTED | REPORTED | REPORTED | DEV |
| CADM-01…03 | Stitch+stories | VERIFIED | VERIFIED :8107–8109 | Yes | Yes | REPORTED | REPORTED | REPORTED | DEV |
| CADM-04…06,08 | Mixed | VERIFIED | VERIFIED | Yes | Yes | Allowlists | REPORTED | REPORTED | DEV constrained |
| CADM-07 | Stories only | ABSENT | ABSENT | No durable store | Wiring only | Intended | None found | None | **NOT OPERATIONAL** |
| STM-01…06 | Stories | VERIFIED | Applications VERIFIED | Yes | :8093–8098 | REPORTED | REPORTED | REPORTED | DEV |
| STM-07…10 | Stories | Partial | On student-service/prefs | Yes | Partial | REPORTED | REPORTED | Mixed | PARTIAL |
| ACD-01…10 | Stitch A–D | VERIFIED | :8083–8092 | Yes | Gateway | G-R04 cutover HELD | REPORTED | REPORTED | DEV; residual SQL |
| FIN/EXM/HRM/CAM/AI | Docs/schemas | Little | Stubs | Bootstrap schemas | None | Aspirational | None | None | **NOT READY** |

## Parent handover corrections (LPR-era claims)

| Parent claim | JAVA tip |
| --- | --- |
| Student service has no `main()` | `StudentApplication.java` **EXISTS** under `services/student-services/student-service/` |
| Scripts_V3.0 missing | **Present** at `database/migrations/Scripts_V3.0/` |
| ~21 pages | **131** `page.tsx` |

## Refresh procedure

Inspect latest `origin/feature/java-backend-integration`; confirm each Built row has Application + gateway + UI; only promote REPORTED→DEMO-VERIFIED after authorized headed re-runs.
