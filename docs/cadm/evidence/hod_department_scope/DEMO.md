# HOD department-scope headed proof (R08)

Date: 2026-12-05T09:51:45.567Z
Viewport: 1440x900
Result: 16 PASS / 0 FAIL

| Story | Step | Result | Detail |
|---|---|---|---|
| CADM-02-US-015 | R08 reaches User Administration | PASS | http://localhost:3000/college/users |
| CADM-02-US-019 | R08 list HTTP OK | PASS | status=200 count=1 |
| CADM-02-US-019 | R08 limited scope flag | PASS | true |
| CADM-02-US-019 | R08 departmentScopeSource names ACD-01 | PASS | GET /api/v1/courses/hod-department-scope (ACD-01; core.departments.head_employee_id → hrm.employees → iam.user_profiles) |
| CADM-02-US-019 | R08 does not list other-department user | PASS | items=1 |
| CADM-02-US-019 | R08 contacts masked or empty list | PASS | count=1 |
| CADM-02-US-018 | R08 out-of-department detail does not reveal existence | PASS | status=404 |
| CADM-02-US-009 | R08 College Admin invite nav not available | PASS | inviteNav=0 |
| CADM-02-US-009 | R08 posture is limited/view (not Manage) | PASS | YOUR POSTURE

Limited view

HOD |
| CADM-02-US-031 | R08 required UI states rendered | PASS | overview/list present |
| CADM-02-US-035 | R08 persona security pack live cells | PASS | list scoped |
| CADM-02-US-037 | R08 headed checklist film captured | PASS | screens + video |
| CADM-04-US-013 | R08 directory own-department scope (no unresolved fail-closed when seed linked) | PASS | status=200 items=0 err= |
| CADM-04-US-040 | R08 raises finding for own department | PASS | status=201 id=6dddb299-abca-46e0-b5d3-56c7cfbcfaf6 |
| CADM-04-US-040 | R08 cannot raise finding for other department | PASS | status=403 |
| CADM-06-synthetic | R08 reports desk opens (no owner-approved definition — synthetic path only) | PASS | http://localhost:3000/college/reports / CampXSync
CAMPX ARCHITECTURE DEV TEST INSTITUTE
Head of Department
SYSTEM DESKS
 |

Reporting positive path: **not claimed** — no owner-approved report definition; synthetic fixture retained.
