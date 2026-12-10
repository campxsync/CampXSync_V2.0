# Project Pending Work and Dependency Register (V2.2)

**Inspection date:** 2026-12-10 (V2.2 HRMS Wave Update)  
**Tip:** `feature/java-backend-integration` @ `17840b87`  
**No secrets printed. No branch switch/commit/push.**  


## Critical

| ID | Area | Description | Status | Priority | Owner decision? |
| --- | --- | --- | --- | --- | --- |
| P-001 | Branches | Integrate LPR landing into JAVA SoR | OPEN | CRITICAL | YES |
| P-002 | CADM-07 | Implement product **or** correct registry + remove nav/wiring | OPEN — docs corrected | CRITICAL | YES |
| P-003 | DB | Verify applied migrations on DEV `azul…` | NOT VERIFIED | CRITICAL | Process |
| P-004 | Prod | Wave 11 halt | BLOCKED | CRITICAL | YES for cutover |
| P-005 | Architecture | Finish residual `@/lib/db` cutover | PARTIAL | HIGH | — |

## Demo blockers

| ID | Item | Status |
| --- | --- | --- |
| P-010 | start_stack gaps STM-02/03/05, ADM-02 | DOCUMENTED |
| P-011 | Missing personas | PARTIAL |
| P-012 | CADM-07 404 nav | OPEN |
| P-013–016 | Rooms HELD; reports HELD; HRM blocked; G-R04 cutover held | BLOCKED/HELD |

## Production

P-020 penetration · P-021 residual SQL · P-022 IADM-05 export · P-023 CADM-08 secrets/retention · P-024 Intelligence live · P-025 mobile · P-026 FIN/EXM/CAM · P-027 backup drills

## Dependency sketch

IADM-01→CADM; IADM-05→exports; IADM-07→CADM-07 CC-02; ACD-01↔CADM-08; HRM→CADM-04 faculty; Facilities→CADM-05 rooms; STM-06 storage→CADM-07 CC-03; Shared audit→privileged modules

---

## V2.2 Update — HRMS Wave `HELD` Stories, Carry-Overs & Remaining Modules

### 1. `HELD` Stories Across `HRM-01`–`HRM-04` (`18` Total)
- **HRM-01 (`4`):** `US-056` (Kafka broker), `US-057` (automated retention/DPDP erasure), `US-058` (unapproved `R04` writes), `US-059` (multi-level reporting-tree traversal `HRM01-OD-04`).
- **HRM-02 (`5`):** `US-068` (Kafka), `US-069` (retention/erasure), `US-070` (encashment payout execution), `US-071` (background SLA auto-escalation timers), `US-072` (automated `HRM-03` comp-off accrual).
- **HRM-03 (`5`):** `US-058` (Kafka), `US-059` (Redis cache), `US-060` (biometric/RFID device master), `US-061` (retention/erasure), `US-062` (comp-off accrual feed to `HRM-02`).
- **HRM-04 (`4`):** `US-048` (Kafka), `US-049` (retention/erasure `HRM04-OD-08`), `US-050` (salary/increment execution), `US-068` (OKR cascading framework). Note: `College Admin (R04)` own-record appraisal access (`HRM04-OD-11`) remains denied by default.

### 2. Carry-Over & Cross-Service Dependencies (`docs/reports/PENDING_AND_BLOCKED_USER_STORIES.csv`)
- **Platform Carry-Overs:** Zero-downtime HikariCP database credential pool rotation (`HRM-03 US-081`, `HRM-04 US-067`); `COMM-01` (`notification-service`) remains an empty stub (fault-isolated fallback active); `hrm.attendance_punches` partition upkeep beyond `p202712`.
- **Cross-Service Wiring:** Live `HRM-01` webhook emission to `HRM-02`/`HRM-03`/`HRM-04`; `HRM-02` wiring to `HRM-03` `/integrations/leave/presence`; `CADM-04` `HrmSourceAdapter` HTTP wiring to `HRM-01`.
- **Remaining Unbuilt Modules:** `HRM-05` Payroll Fixation (`:8119`), `HRM-06` Recruitment, `HRM-07` Exit, `HRM-08` HR Analytics, `HRM-09` Training & Development.
