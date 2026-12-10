# Project Cross-Report Discrepancy Register (V2.2)

**Inspection date:** 2026-12-10 (V2.2 HRMS Wave Update)  
**Working branch:** `feature/java-backend-integration` (no branch switch performed for this audit)  
**Tip SHA:** `17840b87`  
**Also inspected:** `origin/feature/java-backend-integration` @ same tip; `origin/feature/landing-page-redesign` @ `d7c9cc3f19c624fefc8061a2dcafb4b1a28fb406`  
**Methodology:** Read-only Git/object inspection + file tree; **no** TEST-VERIFIED re-runs; **no** live DB connection; **no** commits/pushes  
**Evidence labels:** VERIFIED · TEST-VERIFIED · DEMO-VERIFIED · REPORTED · DOCUMENTED · PARTIAL · BLOCKED · NOT STARTED · NOT VERIFIED · CONFLICTING · OWNER DECISION REQUIRED  


## Scope

Reconcile conflicts among V2.0, gap supplement, MODULE_STATUS_REGISTRY, CADM-08 Step0, and repository tip `17840b87`.

## Discrepancy table

| ID | Report(s) affected | Discrepancy | Evidence | Required correction | Status |
| --- | --- | --- | --- | --- | --- |
| D-001 | MODULE_STATUS_REGISTRY; V2.0 module/service/screen; gap supplement | Registry: CADM-07 “Built in DEV” with `cadm-07-audit-compliance-service` tests 19/19 + STEP0/BUILD_REPORT. Tree: **no** service dir, **no** reports, **no** page, **no** BFF, **no** cadm07 migration | `git cat-file` fatal for service/pom/page/BUILD; only `docs/user-stories/CADM-07_User_Stories.csv`; registry flip in `8c54812c` | Treat CADM-07 as **WIRING ONLY / NOT STARTED product**; correct registry (owner) | **RESOLVED in V2.1 docs** (registry CSV still wrong on tip — pending code/doc fix OWNER) |
| D-002 | CADM08_STEP0_REPORT; start_stack; Gateway | Step0 treats CADM-07 as existing pattern (:8113, `/college/audit-compliance`) while service absent | Step0 C-row cites pattern; `b7b5c28c` adds start_stack CADM-07 block + gateway route without service tree | Document Step0 **assumed** CADM-07; wiring is aspirational | **RESOLVED in V2.1** as DOCUMENTED false premise |
| D-003 | External recall of “23/23 tests / 14/14 headed” vs registry “19/19” | Neither test suite nor headed RESULTS for CADM-07 exist in any Git object | `git log --all` path search empty for Cadm07*.java / cadm-07 evidence | Label prior test claims **NOT FOUND in repo** — possible lost local work or mis-documentation | **OPEN / CONFLICTING** — cannot prove local-only build; cannot claim never coded outside Git |
| D-004 | Registry ACD-02/03/07/08/09 “no UI” | Pages exist: `/college/curricula`, `/subjects`, `/academic-calendar`, `/learning-resources`, `/assessments` | `page.tsx` VERIFIED on tip | Prefer FE tree over registry gaps | **RESOLVED in V2.1** |
| D-005 | Registry ACD-08 “no `/college/resources`” | Conflates CADM-05 campus resources with ACD-08 learning resources | Distinct routes VERIFIED | Keep separate | **RESOLVED in V2.1** |
| D-006 | Service inventory vs start_stack | ADM-02, STM-02/03/05 gateway-routed but not auto-started | start_stack port list VERIFIED | Document manual start | **RESOLVED in V2.1** |
| D-007 | Security audit vs start_stack | Middleware empty-deny vs stack non-prod allowlist fills | middleware `|| ''`; start_stack sets CADM05/06/07/08 | Distinguish code default vs stack override | **RESOLVED in V2.1** |
| D-008 | Parent LPR handover vs JAVA tip | Student no main(); Scripts missing; 21 pages | Superseded on JAVA | Prefer JAVA tip + V2.1 | **RESOLVED** |
| D-009 | Branch SoR | ERP on JAVA; landing on LPR; docs now on JAVA tip `17840b87` | Branch recon | Owner merge decision still OPEN | **OPEN** OWNER DECISION |
| D-010 | Applied DEV DB state | Migrations present; apply status unknown | No live inspect | Keep NOT VERIFIED | **OPEN** |
| D-011 | CADM-07 nav vs page | Nav/middleware/guard for `/college/audit-compliance`; page absent → 404 | nav-config + missing page VERIFIED | Hide nav or implement | **OPEN** pending owner |
| D-012 | Rate-limiter claims | CADM-05/06 close-outs said gateway limiter absent; later CADM-08 era built data-movement + desk groups REPORTED | GatewayRateLimiter + CADM08 reports | Partial historical stale text | **PARTIAL** — do not claim all CADM desk limits DEMO-VERIFIED this session |

## Correction log (V2.1 documentation only)

| Change | From | To |
| --- | --- | --- |
| CADM-07 product status | Built / CONFLICTING mixed | **Specification PARTIAL; Design NOT STARTED; FE NOT STARTED; BE NOT STARTED; API/Gateway PARTIAL (route only); DB NOT STARTED; Runtime NOT STARTED; Demo NOT FOUND** |
| ACD UI gaps | Registry “no page” | Pages VERIFIED where listed |
| Allowlists | Ambiguous | Code empty-deny; start_stack non-prod override table |

## Still open after V2.1

D-003 (lost local CADM-07?), D-009 (SoR merge), D-010 (applied DB), D-011 (nav fix), registry CSV still incorrect on tip until owner authorizes edit.

---

## V2.2 Update — HRMS Wave (`HRM-01`–`HRM-04`) Cross-Report Reconciliation

Verified zero discrepancies between:
- `docs/MODULE_STATUS_REGISTRY.csv`
- `docs/reports/HRM01_BUILD_REPORT.md` through `HRM04_BUILD_REPORT.md`
- `docs/user-stories/HRM01_USER_STORIES.csv` (`65`), `HRM02_USER_STORIES.csv` (`78`), `HRM03_USER_STORIES.csv` (`81`), `HRM04_USER_STORIES.csv` / `HRM04_USER_STORIES_V1_1_FINAL.csv` (`68`)
- `docs/reports/PENDING_AND_BLOCKED_USER_STORIES.csv` (`161` rows)
- `docs/project-handover/v2.2/` (12 documents).
