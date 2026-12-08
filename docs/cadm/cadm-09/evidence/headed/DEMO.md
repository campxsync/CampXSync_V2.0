# CADM-09 Timetable Management — Headed Proof

- **Generated:** 2026-12-08T06:43:56.157Z
- **Viewport:** 1440x900 (headed Chromium with video)
- **Summary:** 15 PASS / 0 FAIL

| Step | Status | Detail |
|---|---|---|
| R05 Principal /college/timetable loaded with not-checked notices | PASS | Faculty availability has not been checked. \| Room availability has not been checked. |
| R05 Principal Create Draft via UI | PASS | Draft created. |
| R05 Principal 5-state validation summary | PASS | Validation ChecksBATCH_SECTION_OVERLAP: No overlapping entries for the same batch/sectionPASSEDCALENDAR_WORKING_DAY: ACD-07 Academic Calendar unavailable; calendar day check did not completeCONFLICTSU |
| R04 College Admin view-only & BFF mutation denied (403) | PASS | hasCreate=false, bffPost=403 |
| R10 Faculty neutral notice & write denied (403) | PASS | notice="Faculty timetable view is not available in this release", bffPost=403 |
| HOD parked by allowlist (/access-denied) | PASS | http://localhost:3000/access-denied?reason=forbidden |
| COORDINATOR parked by allowlist (/access-denied) | PASS | http://localhost:3000/access-denied?reason=forbidden |
| API POST /drafts denied for college_admin | PASS | HTTP 403 |
| API POST /drafts denied for hod | PASS | HTTP 403 |
| API POST /drafts denied for coordinator | PASS | HTTP 403 |
| API POST /drafts denied for faculty | PASS | HTTP 403 |
| API POST /drafts denied for student1 | PASS | HTTP 403 |
| API POST /drafts denied for auditor | PASS | HTTP 403 |
| API POST /drafts denied for registrar | PASS | HTTP 403 |
| Restart proof pre-restart draft+publish created | PASS | tt=c349f61f-773f-4d55-869b-62220fa7ff56 |