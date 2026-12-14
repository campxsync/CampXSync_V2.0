# CampXSync Screen, BFF Route & Middleware Inventory (V2.3)

- **Inspection date:** `2026-12-14`
- **Live Frontend Scan (`frontend/src/app/`):** `157` Next.js `page.tsx` routes · `204` `/api/**/route.ts` BFF routes
- **Middleware (`frontend/src/middleware.ts`):** `14` fail-closed `CAMPX_*_ALLOWLIST` env guards

---

## 1. Pre-Registry Planned Workspaces (from `HANDOVER_NOTES.md`)
| Code | Name | Status | Port & Prefix | Planned UI Routes | Notes |
|---|---|---|---|---|---|
| `HRM-08` | HR Analytics & Reports | **Gate G0 Complete / G3 SQL Drafted (PAUSED)** | `:8122` (`/api/v1/hrm/08/*`, `hrm08` 60/min, `hrm08-export` 10/min) | `/my/analytics`, `/college/hr-analytics/overview`, `/college/hr-analytics/reports`, `/college/hr-analytics/admin` | `53` stories (`48` MVP / `5` HELD; `US-051` G0 done); `STEP0_INVENTORY_REPORT.md` complete; 2 G3 SQL migrations drafted on disk (NOT APPLIED TO DEV); `0/14` canonical `hrm08.*` keys live yet (`iam.api_clients` per-client `R27` isolation & `R05` institution vs. single-college scope confirmed in G0). |

---

---

## 2. Fail-Closed Middleware Allowlists (`frontend/src/middleware.ts`)
- `CAMPX_CADM04_ALLOWLIST`
- `CAMPX_CADM05_ALLOWLIST`
- `CAMPX_CADM06_ALLOWLIST`
- `CAMPX_CADM07_ALLOWLIST`
- `CAMPX_CADM08_ALLOWLIST`
- `CAMPX_CADM09_ALLOWLIST`
- `CAMPX_HRM01_ALLOWLIST`
- `CAMPX_HRM02_ALLOWLIST`
- `CAMPX_HRM03_ALLOWLIST`
- `CAMPX_HRM04_ALLOWLIST`
- `CAMPX_HRM05_ALLOWLIST`
- `CAMPX_HRM06_ALLOWLIST`
- `CAMPX_HRM07_ALLOWLIST`
- `CAMPX_HRM08_ALLOWLIST`

---

## 3. Page Route Distribution by Prefix (89 Groups)
| Route Prefix | Pages |
|---|---:|
| `/` | 1 |
| `/access-denied` | 1 |
| `/careers/[tenantSlug]` | 1 |
| `/careers/my-applications` | 1 |
| `/college` | 1 |
| `/college/academic-analytics` | 1 |
| `/college/academic-calendar` | 1 |
| `/college/access` | 10 |
| `/college/account-provisioning` | 1 |
| `/college/admissions` | 5 |
| `/college/assessments` | 1 |
| `/college/attendance` | 1 |
| `/college/attendance-hr` | 1 |
| `/college/audit` | 1 |
| `/college/audit-compliance` | 1 |
| `/college/batches` | 1 |
| `/college/courses` | 1 |
| `/college/curricula` | 1 |
| `/college/departments` | 1 |
| `/college/directory` | 8 |
| `/college/documents` | 1 |
| `/college/enrollment` | 1 |
| `/college/exit-management` | 3 |
| `/college/faculty` | 1 |
| `/college/governance` | 1 |
| `/college/guardians` | 1 |
| `/college/hrm` | 1 |
| `/college/integrations` | 1 |
| `/college/learning-resources` | 1 |
| `/college/leave` | 1 |
| `/college/lifecycle` | 1 |
| `/college/payroll-fixation` | 4 |
| `/college/performance` | 1 |
| `/college/profile` | 1 |
| `/college/recruitment` | 5 |
| `/college/reports` | 1 |
| `/college/resources` | 2 |
| `/college/security` | 1 |
| `/college/students` | 1 |
| `/college/subjects` | 1 |
| `/college/timetable` | 1 |
| `/college/users` | 7 |
| `/faculty` | 1 |
| `/faculty/advisees` | 1 |
| `/faculty/attendance` | 1 |
| `/faculty/attendance-hr` | 1 |
| `/faculty/leave` | 1 |
| `/faculty/performance` | 1 |
| `/faculty/profile` | 1 |
| `/faculty/roster` | 1 |
| `/faculty/sessions` | 1 |
| `/faculty/timetable` | 1 |
| `/guardian/linked-views` | 1 |
| `/institution` | 1 |
| `/institution/access` | 5 |
| `/institution/analytics` | 1 |
| `/institution/billing` | 1 |
| `/institution/colleges` | 3 |
| `/institution/configuration` | 1 |
| `/institution/governance` | 1 |
| `/institution/lifecycle` | 1 |
| `/institution/operations` | 1 |
| `/institution/profile` | 1 |
| `/institution/security` | 1 |
| `/login` | 1 |
| `/my/careers` | 1 |
| `/my/compensation` | 1 |
| `/my/exit` | 1 |
| `/platform` | 1 |
| `/platform/analytics` | 2 |
| `/platform/audit` | 1 |
| `/platform/billing` | 2 |
| `/platform/configuration` | 7 |
| `/platform/governance` | 2 |
| `/platform/identity` | 15 |
| `/platform/institutes` | 3 |
| `/platform/lifecycle` | 1 |
| `/platform/operations` | 1 |
| `/platform/security` | 2 |
| `/reset-password` | 1 |
| `/student` | 1 |
| `/student/address` | 1 |
| `/student/admissions` | 1 |
| `/student/corrections` | 1 |
| `/student/documents` | 1 |
| `/student/enrollment` | 1 |
| `/student/guardians` | 1 |
| `/student/lifecycle` | 1 |
| `/student/timetable` | 1 |

### All Live Next.js Pages (157 Routes)
- `/`
- `/access-denied`
- `/careers/[tenantSlug]`
- `/careers/my-applications`
- `/college`
- `/college/academic-analytics`
- `/college/academic-calendar`
- `/college/access`
- `/college/access/approvals`
- `/college/access/assignments`
- `/college/access/assignments/[id]`
- `/college/access/audit`
- `/college/access/catalogue`
- `/college/access/delegations`
- `/college/access/effective`
- `/college/access/request`
- `/college/access/review`
- `/college/account-provisioning`
- `/college/admissions`
- `/college/admissions/applications/[id]`
- `/college/admissions/approvals`
- `/college/admissions/intakes`
- `/college/admissions/offers`
- `/college/assessments`
- `/college/attendance`
- `/college/attendance-hr`
- `/college/audit`
- `/college/audit-compliance`
- `/college/batches`
- `/college/courses`
- `/college/curricula`
- `/college/departments`
- `/college/directory`
- `/college/directory/account-links`
- `/college/directory/corrections`
- `/college/directory/faculty`
- `/college/directory/history`
- `/college/directory/quality`
- `/college/directory/students`
- `/college/directory/students/[id]`
- `/college/documents`
- `/college/enrollment`
- `/college/exit-management/cases`
- `/college/exit-management/clearances`
- `/college/exit-management/closure`
- `/college/faculty`
- `/college/governance`
- `/college/guardians`
- `/college/hrm`
- `/college/integrations`
- `/college/learning-resources`
- `/college/leave`
- `/college/lifecycle`
- `/college/payroll-fixation/approvals`
- `/college/payroll-fixation/batches`
- `/college/payroll-fixation/catalog`
- `/college/payroll-fixation/fixations`
- `/college/performance`
- `/college/profile`
- `/college/recruitment/interviews`
- `/college/recruitment/offers`
- `/college/recruitment/onboarding`
- `/college/recruitment/pipeline`
- `/college/recruitment/requisitions`
- `/college/reports`
- `/college/resources`
- `/college/resources/campuses/[id]`
- `/college/security`
- `/college/students`
- `/college/subjects`
- `/college/timetable`
- `/college/users`
- `/college/users/[id]`
- `/college/users/[id]/action`
- `/college/users/history`
- `/college/users/invite`
- `/college/users/list`
- `/college/users/roles`
- `/faculty`
- `/faculty/advisees`
- `/faculty/attendance`
- `/faculty/attendance-hr`
- `/faculty/leave`
- `/faculty/performance`
- `/faculty/profile`
- `/faculty/roster`
- `/faculty/sessions`
- `/faculty/timetable`
- `/guardian/linked-views`
- `/institution`
- `/institution/access`
- `/institution/access/delegations`
- `/institution/access/profiles/[id]`
- `/institution/access/requests`
- `/institution/access/reviews`
- `/institution/analytics`
- `/institution/billing`
- `/institution/colleges`
- `/institution/colleges/[id]`
- `/institution/colleges/new`
- `/institution/configuration/delegations`
- `/institution/governance`
- `/institution/lifecycle`
- `/institution/operations`
- `/institution/profile`
- `/institution/security`
- `/login`
- `/my/careers`
- `/my/compensation`
- `/my/exit`
- `/platform`
- `/platform/analytics`
- `/platform/analytics/audit`
- `/platform/audit`
- `/platform/billing`
- `/platform/billing/audit`
- `/platform/configuration`
- `/platform/configuration/[key]`
- `/platform/configuration/delegations`
- `/platform/configuration/diagnostics`
- `/platform/configuration/drafts`
- `/platform/configuration/policies`
- `/platform/configuration/versions`
- `/platform/governance`
- `/platform/governance/audit`
- `/platform/identity`
- `/platform/identity/catalog-changes`
- `/platform/identity/delegations`
- `/platform/identity/evidence`
- `/platform/identity/governance`
- `/platform/identity/grant-queue`
- `/platform/identity/handover`
- `/platform/identity/matrix`
- `/platform/identity/profiles`
- `/platform/identity/profiles/[id]`
- `/platform/identity/register`
- `/platform/identity/registrations`
- `/platform/identity/requests`
- `/platform/identity/reviews`
- `/platform/identity/technical`
- `/platform/institutes`
- `/platform/institutes/[id]`
- `/platform/institutes/new`
- `/platform/lifecycle`
- `/platform/operations`
- `/platform/security`
- `/platform/security/audit`
- `/reset-password`
- `/student`
- `/student/address`
- `/student/admissions`
- `/student/corrections`
- `/student/documents`
- `/student/enrollment`
- `/student/guardians`
- `/student/lifecycle`
- `/student/timetable`

---

## 4. BFF Route Distribution by Prefix (10 Groups)
| API Prefix | Routes |
|---|---:|
| `/api/auth` | 2 |
| `/api/college` | 62 |
| `/api/faculty` | 6 |
| `/api/guardian` | 1 |
| `/api/hrm` | 1 |
| `/api/institution` | 33 |
| `/api/my` | 2 |
| `/api/platform` | 73 |
| `/api/student` | 23 |
| `/api/user` | 1 |

### All Live Next.js BFF Routes (204 Routes)
- `/api/auth/resolve`
- `/api/auth/test-session`
- `/api/college/academic-analytics`
- `/api/college/academic-calendar`
- `/api/college/access`
- `/api/college/access/assignments/[id]/revoke`
- `/api/college/access/delegations`
- `/api/college/access/delegations/[id]/revoke`
- `/api/college/access/requests`
- `/api/college/access/requests/[id]/[action]`
- `/api/college/account-provisioning`
- `/api/college/admissions/applications`
- `/api/college/admissions/applications/[id]`
- `/api/college/admissions/applications/[id]/assign`
- `/api/college/admissions/applications/[id]/decision`
- `/api/college/admissions/applications/[id]/documents`
- `/api/college/admissions/applications/[id]/documents/[docId]/verify`
- `/api/college/admissions/applications/[id]/handover`
- `/api/college/admissions/applications/[id]/offers`
- `/api/college/admissions/applications/[id]/reviews`
- `/api/college/admissions/intakes`
- `/api/college/assessments`
- `/api/college/attendance-hr`
- `/api/college/attendance/corrections`
- `/api/college/attendance/records`
- `/api/college/attendance/report`
- `/api/college/attendance/sessions`
- `/api/college/audit-compliance`
- `/api/college/batches`
- `/api/college/courses`
- `/api/college/curricula`
- `/api/college/dashboard`
- `/api/college/departments`
- `/api/college/directory`
- `/api/college/documents/access-grants`
- `/api/college/documents/requirements`
- `/api/college/documents/types`
- `/api/college/documents/verifications`
- `/api/college/enrollment`
- `/api/college/exit-management/[[...path]]`
- `/api/college/faculty`
- `/api/college/governance`
- `/api/college/guardians`
- `/api/college/hrm`
- `/api/college/integrations`
- `/api/college/learning-resources`
- `/api/college/leave`
- `/api/college/lifecycle`
- `/api/college/payroll-fixation/[...path]`
- `/api/college/performance`
- `/api/college/profile`
- `/api/college/programs`
- `/api/college/reports`
- `/api/college/resources`
- `/api/college/security`
- `/api/college/students`
- `/api/college/students/assign-batch`
- `/api/college/subjects`
- `/api/college/timetable`
- `/api/college/timetable/actions`
- `/api/college/timetable/department/[departmentId]`
- `/api/college/timetable/entries`
- `/api/college/timetable/entries/[id]`
- `/api/college/users`
- `/api/faculty/attendance-hr`
- `/api/faculty/dashboard`
- `/api/faculty/enrollment`
- `/api/faculty/leave`
- `/api/faculty/lifecycle`
- `/api/faculty/performance`
- `/api/guardian/linked-views`
- `/api/hrm/06/[...path]`
- `/api/institution/access`
- `/api/institution/access/ceilings/evaluate`
- `/api/institution/access/delegations`
- `/api/institution/access/delegations/[id]/revoke`
- `/api/institution/access/grants/assign`
- `/api/institution/access/grants/revoke`
- `/api/institution/access/profiles/[id]`
- `/api/institution/access/profiles/[id]/status`
- `/api/institution/access/profiles/invite`
- `/api/institution/access/requests`
- `/api/institution/access/requests/[id]/decide`
- `/api/institution/access/reviews`
- `/api/institution/access/reviews/[id]`
- `/api/institution/access/reviews/[id]/items/[itemId]/decide`
- `/api/institution/analytics`
- `/api/institution/billing`
- `/api/institution/billing/invoices`
- `/api/institution/billing/plan-changes`
- `/api/institution/billing/usage`
- `/api/institution/colleges`
- `/api/institution/colleges/[id]`
- `/api/institution/colleges/[id]/first-admin/onboarding`
- `/api/institution/colleges/[id]/handover`
- `/api/institution/configuration/delegable-catalogue`
- `/api/institution/configuration/delegations`
- `/api/institution/configuration/delegations/[id]/renew`
- `/api/institution/configuration/delegations/[id]/revoke`
- `/api/institution/desk`
- `/api/institution/governance`
- `/api/institution/lifecycle-requests`
- `/api/institution/operations`
- `/api/institution/profile`
- `/api/institution/security`
- `/api/my/compensation/[...path]`
- `/api/my/exit/[[...path]]`
- `/api/platform/analytics`
- `/api/platform/billing`
- `/api/platform/billing/subscriptions/attach`
- `/api/platform/colleges/[id]`
- `/api/platform/colleges/[id]/first-admin/onboarding`
- `/api/platform/colleges/[id]/handover`
- `/api/platform/configuration`
- `/api/platform/configuration/consumer/diagnostics`
- `/api/platform/configuration/delegable-catalogue`
- `/api/platform/configuration/delegations`
- `/api/platform/configuration/delegations/[id]/renew`
- `/api/platform/configuration/delegations/[id]/revoke`
- `/api/platform/configuration/drafts`
- `/api/platform/configuration/drafts/[id]`
- `/api/platform/configuration/drafts/[id]/decide`
- `/api/platform/configuration/drafts/[id]/publish`
- `/api/platform/configuration/drafts/[id]/submit`
- `/api/platform/configuration/drafts/[id]/validate`
- `/api/platform/configuration/keys/[key]`
- `/api/platform/configuration/policy-drafts`
- `/api/platform/configuration/versions/[id]/corrective-publish`
- `/api/platform/configuration/versions/compare`
- `/api/platform/governance`
- `/api/platform/identity`
- `/api/platform/identity/break-glass/[id]/decide`
- `/api/platform/identity/break-glass/sessions/[id]/close`
- `/api/platform/identity/catalog-changes`
- `/api/platform/identity/catalog-changes/[id]/decide`
- `/api/platform/identity/ceilings/evaluate`
- `/api/platform/identity/claims/contract`
- `/api/platform/identity/evidence`
- `/api/platform/identity/governance`
- `/api/platform/identity/grant-requests`
- `/api/platform/identity/grant-requests/[id]/decision`
- `/api/platform/identity/grant-requests/[id]/validate`
- `/api/platform/identity/grants/appoint-r03`
- `/api/platform/identity/grants/assign`
- `/api/platform/identity/grants/r03-change/[id]/decide`
- `/api/platform/identity/grants/revoke`
- `/api/platform/identity/handover`
- `/api/platform/identity/matrix`
- `/api/platform/identity/profiles/[id]`
- `/api/platform/identity/profiles/[id]/status`
- `/api/platform/identity/profiles/invite`
- `/api/platform/identity/quorum/[id]/decide`
- `/api/platform/identity/register`
- `/api/platform/identity/register/[key]/holders`
- `/api/platform/identity/requests`
- `/api/platform/identity/requests/[id]/decide`
- `/api/platform/identity/service-registrations`
- `/api/platform/identity/service-registrations/[id]/decision`
- `/api/platform/identity/service-registrations/[id]/validate`
- `/api/platform/identity/v2/access-reviews`
- `/api/platform/identity/v2/access-reviews/[id]/items/[itemId]/decision`
- `/api/platform/identity/v2/delegations`
- `/api/platform/identity/v2/delegations/[id]/revoke`
- `/api/platform/identity/v2/delegations/[id]/status`
- `/api/platform/institutes`
- `/api/platform/institutes/[id]`
- `/api/platform/institutes/[id]/appoint-admin`
- `/api/platform/institutes/[id]/archive`
- `/api/platform/institutes/[id]/colleges`
- `/api/platform/institutes/[id]/first-admin/onboarding`
- `/api/platform/institutes/[id]/history`
- `/api/platform/institutes/[id]/lifecycle-requests`
- `/api/platform/institutes/[id]/reactivate`
- `/api/platform/institutes/[id]/suspend`
- `/api/platform/institutes/summary`
- `/api/platform/lifecycle`
- `/api/platform/lifecycle/[id]/decide`
- `/api/platform/onboard-tenant`
- `/api/platform/operations`
- `/api/platform/security`
- `/api/student/[id]/address`
- `/api/student/[id]/corrections`
- `/api/student/[id]/history`
- `/api/student/admissions/applications`
- `/api/student/admissions/applications/[id]/accept-offer`
- `/api/student/admissions/documents`
- `/api/student/documents`
- `/api/student/documents/[id]/access-log`
- `/api/student/documents/[id]/audit-trail`
- `/api/student/documents/[id]/resubmit`
- `/api/student/documents/[id]/retention`
- `/api/student/documents/checklist`
- `/api/student/documents/resubmit`
- `/api/student/documents/sharing-consent`
- `/api/student/documents/signed-url`
- `/api/student/enrollment`
- `/api/student/guardians`
- `/api/student/lifecycle`
- `/api/student/link-status`
- `/api/student/me`
- `/api/student/portal-dashboard`
- `/api/student/portal-preferences`
- `/api/student/timetable`
- `/api/user/preferences`
