# HOD acd07 / acd05 department-scope verify

**Result:** 7/7 PASS (0 FAIL)

| Step | Result | Detail |
|---|---|---|
| HOD batches desk reachable | PASS | http://localhost:3000/college/batches |
| HOD in-department batch create (acd07) ALLOW | PASS | status=201 body={"success":true,"data":{"id":"60317044-70aa-4c9c-b058-dc43ca21ec29","batchId":"60317044-70aa-4c9c-b058-dc43ca21ec29","batchCode":"HOD-OWN-MXCWZVZT","name":"HOD own-dept batch MXCWZVZT","courseId":"a0000000-0000-0000-0000-000000000040","curriculumId":"","departmentId":"","campusId |
| HOD out-of-department batch create (acd07) DENY | PASS | status=422 body={"success":false,"status":422,"error":{"code":"ACD_BATCH_COURSE_INVALID","errorCode":"ACD_BATCH_COURSE_INVALID","message":"Program c08a0000-0000-4000-8000-00000000a0d2 is invalid, inactive, or outside caller acd02/acd07 resource scope","detail":"Program c08a0000-0000-4000-8000-00000000a0d2 is invalid, inactive, or outs |
| Desk catalogue for faculty-allocation probe | PASS | version=a0000000-0000-0000-0000-000000000037 subjects=3 sections=1 faculty=1 usingFallbacks=false |
| HOD in-department faculty allocation path (acd05 via slot create) ALLOW | PASS | status=409 detail={"type":"https://campxsync.edu/errors/acd_timetable_conflict","title":"Error","status":409,"detail":"Batch/Section schedule conflict: section is already scheduled for another class during this time period.","errorCode":" |
| HOD out-of-department faculty allocation path DENY (typed 403) | PASS | status=403 errorCode=ACD_TIMETABLE_HOD_DEPARTMENT_DENIED detail={"type":"https://campxsync.edu/errors/acd_timetable_hod_department_denied","title":"Forbidden","status":403,"detail":"Subject is not visible within Head of Department department scope.","errorCode":"ACD_TIMETABLE_HOD_DEPARTMENT_DENIED"} |
| HOD timetable desk still loads after audit fix | PASS | heading=1 unavailable=0 |
