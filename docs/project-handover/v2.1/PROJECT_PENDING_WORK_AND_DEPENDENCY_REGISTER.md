# Project Pending Work and Dependency Register (V2.1)

**Inspection date:** 2026-12-08  
**Tip:** `feature/java-backend-integration` @ `7568a4d723808aa1fb9f2c4bad3dd90541bad152`  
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
