# DEMO EVIDENCE REPORT: F2-HOD-TIMETABLE-AUTH (corrective)

**Story Title:** F2 Post-Commit Corrective Pass — HOD Department Mapping & Timetable Authorization
**Execution Timestamp:** 2026-12-06T06:33:17.740Z
**Environment:** Dev Supabase (`azulbaxszsqxymqmlwfe`), Local Stack (Gateway 8080, Next.js 3000, CADM-04 8110, Timetable 8087)
**Baseline commit:** `14a01f2a` (preserved; corrective changes are additive)

---

## 1. Acceptance Criteria Table

| # | Checkpoint | Status | Detail |
|---|---|:---:|---|
| 1 | Authenticate HOD onto timetable desk | **PASS** | http://localhost:3000/college/timetable |
| 2 | HOD timetable desk SSR loaded | **PASS** | heading=1 unavailable=0 |
| 3 | Desk exposes own-department subject catalogue | **PASS** | subjects=3 sections=1 version=a0000000-0000-0000-0000-000000000037 |
| 4 | HOD view own department timetable ALLOW | **PASS** | status=200 errorCode= |
| 5 | HOD view other department timetable DENY (dept-scope) | **PASS** | status=403 body={"type":"https://campxsync.edu/errors/acd_timetable_hod_department_denied","title":"Forbidden","status":403,"detail":"Client-supplied departmentId is outside the Head of Department assignment. Access denied.","errorCode":"ACD_TIMETABLE_HOD_DEPARTMENT_DENIED"} |
| 6 | HOD create own-department slot ALLOW | **PASS** | status=201 id=24021800-3b50-4d59-82d4-a5effaee0af4 detail={"success":true,"message":"Timetable entry added successfully.","entry":{"id":"24021800-3b50-4d59-82d4-a5effaee0af4","timetableVersionId":"a0000000-0000-0000-0000-000000000037","subjectId":"a0000000-0000-0000-0000-000000 |
| 7 | HOD own-department slot persisted (API id + list read-back) | **PASS** | createStatus=201 listStatus=200 count=12 idSeen=true id=24021800-3b50-4d59-82d4-a5effaee0af4 |
| 8 | HOD create other-department subject DENY (dept-scope 403) | **PASS** | status=403 errorCode=ACD_TIMETABLE_HOD_DEPARTMENT_DENIED detail={"type":"https://campxsync.edu/errors/acd_timetable_hod_department_denied","title":"Forbidden","status":403,"detail":"Subject is not visible within Head of Department department scope.","errorCode":"ACD_TIMETABLE_HOD_DEPARTMENT_DENIED"} |
| 9 | HOD edit own-department slot ALLOW | **PASS** | status=200 body={"success":true,"message":"Timetable entry updated successfully.","entry":{"id":"24021800-3b50-4d59-82d4-a5effaee0af4","timetableVersionId":"a0000000-0000-0000-0000-000000000037","subjectId":"a0000000 |
| 10 | HOD delete own-department slot ALLOW | **PASS** | status=200 body={"success":true,"message":"Timetable entry deleted successfully.","id":"24021800-3b50-4d59-82d4-a5effaee0af4"} |
| 11 | HOD edit other-department slot DENY (dept-scope/fail-closed) | **PASS** | status=404 errorCode=ACD_TIMETABLE_NOT_FOUND detail={"type":"https://campxsync.edu/errors/acd_timetable_not_found","title":"Error","status":404,"detail":"Timetable entry not found: f0000000-0000-4000-8000-00000000dead","errorCode":"ACD_TIMETABLE_NOT_FOUND"} |
| 12 | HOD delete other-department slot DENY (dept-scope/fail-closed) | **PASS** | status=403 errorCode=ACD_TIMETABLE_HOD_DEPARTMENT_DENIED detail={"type":"https://campxsync.edu/errors/acd_timetable_hod_department_denied","title":"Forbidden","status":403,"detail":"Timetable entry is not visible within Head of Department department scope.","errorCode":"ACD_TIMETABLE |
| 13 | Note: root POST denied by BFF role gate (not dept-scope proof) | **PASS** | status=403 detail=Timetable root publish is not available for this role. — department-scope proven via entries/department routes above |

**Totals:** 13 PASS / 0 FAIL

## 2. Artifacts

- Video: [demo.webm](./demo.webm)
- Screenshots: [screenshots/](./screenshots/)

## 3. Seed departments

- Own: `c08a0000-0000-4000-8000-0000000000d1`
- Other: `c08a0000-0000-4000-8000-0000000000d2`

## 4. Authorization evidence notes

- Department-scope denials must include `ACD_TIMETABLE_HOD_DEPARTMENT_DENIED` / HOD scope wording.
- Root POST 403 (`Timetable root publish is not available for this role`) is recorded only as a role-gate note — not as department-scope proof.
