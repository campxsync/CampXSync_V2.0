# Project Demo and Operational Readiness

## Executive readiness verdict

| Target | Verdict | Why |
| --- | --- | --- |
| DEV module demos on JAVA tip | **PARTIAL READY** | Many headed demos REPORTED; requires Windows start_stack, DEV DB, personas, correct branch |
| Single “full college ERP” demo | **NOT READY** | FIN/EXM/HRM/CAM missing; CADM-07 broken; reports empty; rooms HELD; branch split |
| Public landing demo | **READY on LPR tip** (separate line) | Not integrated with JAVA tip |
| Production | **NOT READY** | Wave 11 halt; security suites; residual SQL; secrets/export/retention |

## Demo blockers (ordered)

1. **Wrong branch checkout** → missing desks or missing landing (P-001).  
2. **CADM-07 nav 404** undermines admin story (P-002/P-012).  
3. **Missing `.env.audit` personas** for multi-role film.  
4. **Expecting real CADM-06 reports / room desks / faculty HRM** → will fail honestly.  
5. **Gateway/services not started** → BFFs fail.  
6. **STM-02/03/05 or ADM-02 needed but not in default `start_stack`** → start manually.  
7. **Production credentials** → forbidden; use DEV only.  
8. **Expecting public `/` on JAVA tip** → redirects to login (landing is LPR line).

## Suggested DEV demo spine (supported by evidence — do not invent extras)

1. Login as platform_admin → IADM institutes (REPORTED Demo-verified).  
2. Institution admin colleges/access.  
3. College admin profile/users/access (CADM-01…03).  
4. Directory students (CADM-04) — faculty limited.  
5. Campus resources overview (CADM-05) — campuses only.  
6. Reports desk empty catalogue (CADM-06).  
7. Integrations course import as Principal R05 (CADM-08) if REAL_FLOWS on.  
8. ACD courses/subjects/batches/timetable/attendance (wave demos REPORTED).  
9. STM lifecycle/documents/student portal slices (REPORTED).  
10. Faculty attendance take (MVP path).  

Skip: CADM-07, finance, exams, mobile, real exports.

## Operational readiness checklist

| Check | State |
| --- | --- |
| Documented start/stop | YES (`start_stack`/`stop_stack`) DOCUMENTED |
| Health script | DOCUMENTED `check_stack.ps1` — not run here |
| Logging | logger + service logs under start_stack logDir DOCUMENTED |
| Rollback SQL files | Many paired rollbacks VERIFIED as files |
| On-call / prod runbooks | NOT VERIFIED complete |
| Monitoring/alerting | NOT VERIFIED |

## Evidence packs to show stakeholders

- `docs/demos/**` headed films (JAVA)  
- `docs/cadm/**/evidence/headed`  
- `docs/MODULE_STATUS_REGISTRY.csv` **with CADM-07 caveat**  
- This V2 package under `docs/project-handover/v2/`
