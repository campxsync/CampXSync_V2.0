# CADM-02 R08 HOD limited-view headed evidence

**Date:** 2026-12-02T08:52:02.115Z
**Actor:** Head of Department (HOD / R08)
**Contract:** `GET /api/v1/courses/hod-department-scope` (ACD-01)

| Step | Result | Detail |
|---|---|---|
| R08 HOD reaches User Administration | PASS | http://localhost:3000/college/users |
| R08 list HTTP OK | PASS | status=200 count=1 |
| R08 limited scope flag | PASS | true |
| R08 departmentScopeSource names ACD-01 | PASS | GET /api/v1/courses/hod-department-scope (ACD-01; core.departments.head_employee_id → hrm.employees → iam.user_profiles) |
| R08 does not list other-department user | PASS | items=1 |
| R08 contacts masked or empty list | PASS | count=1 |
| R08 out-of-department detail does not reveal existence | PASS | status=404 |
| R08 College Admin invite nav not available | PASS | inviteNav=0 |
| R08 posture is limited/view (not Manage) | PASS | YOUR POSTURE

Limited view

HOD |
| R08 manage CTA surface absent or non-admin | PASS | manageHint=1 |

**Summary:** 10 PASS / 0 FAIL

Artifacts: PNGs + video/ under this folder; list_payload.json; out_of_dept_detail.json
