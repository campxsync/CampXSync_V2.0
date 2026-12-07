# HOD department-only verification

**When:** 2026-12-07T06:54:24.677Z
**Result:** 10/10 PASS (0 FAIL)

| Step | Result | Detail |
|---|---|---|
| Authenticate HOD onto timetable desk | PASS | http://localhost:3000/college/timetable |
| HOD timetable desk loads (department-only assignment) | PASS | heading=1 unavailable=0 |
| Desk exposes own-department subject catalogue | PASS | subjects=3 sections=1 faculty=1 version=a0000000-0000-0000-0000-000000000037 |
| HOD view own department ALLOW | PASS | status=200 |
| HOD view other department typed 403 | PASS | status=403 body={"type":"https://campxsync.edu/errors/acd_timetable_hod_department_denied","title":"Forbidden","status":403,"detail":"Client-supplied departmentId is outside the Head of Department assignment. Access denied.","errorCode":"ACD_TIMETABLE_HOD_DEPARTMENT_DENIED"} |
| HOD in-department slot create ALLOW | PASS | status=201 detail={"success":true,"message":"Timetable entry added successfully.","entry":{"id":"45537ebb-7c65-4532-bc9a-026897a9c5cb","timetableVersionId":"a0000000-0000-0000-0000-000000000037","subjectId":"a0000000-0000-0000-0000-000000 |
| HOD out-of-department slot create typed 403 | PASS | status=403 errorCode=ACD_TIMETABLE_HOD_DEPARTMENT_DENIED detail={"type":"https://campxsync.edu/errors/acd_timetable_hod_department_denied","title":"Forbidden","status":403,"detail":"Subject is not visible within Head of Department department scope.","errorCode":"ACD_TIMETABLE_HOD_DEPARTMENT_DENIED"} |
| HOD attendance write denied (view/review only) | PASS | status=403 body={"type":"https://campxsync.edu/errors/forbidden","title":"Forbidden","status":403,"detail":"Unauthorized: insufficient privileges to create attendance sessions (matrix ACD-08)."} |
| HOD attendance desk view reachable | PASS | url=http://localhost:3000/college/attendance |
| HOD timetable root publish denied | PASS | status=403 |
