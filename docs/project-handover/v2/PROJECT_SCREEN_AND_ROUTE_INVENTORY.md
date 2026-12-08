# Project Screen and Route Inventory

**Tip:** `origin/feature/java-backend-integration` @ `b7822ca19ccaaafce322b71c1270f1bba1878ebb`  
**Counts (VERIFIED):** 131 `page.tsx` URLs; 191 `route.ts` handlers. LPR has 21 pages.

## Applications / surfaces

| Surface | Path | Status |
| --- | --- | --- |
| Primary ERP UI | `frontend/` Next.js 15 | Primary — VERIFIED on JAVA (131 pages) |
| Public `/` behaviour | JAVA middleware: unauthenticated `/` → `/login`; LPR/HEAD: public landing allowed | **CONFLICTING branch UX** (VERIFIED) |
| Public landing apps | `home/`, `sites/public-landing/` on LPR/handover line | Authoritative marketing UX on LPR — VERIFIED |
| Vite prototype | `frontend-web/` | Present on **JAVA tip**; may be absent on LPR working tree |
| Mobile | `mobile-app/.gitkeep` | NOT STARTED |
| Stitch designs | `docs/design/stitch/**` on JAVA | CADM-01…05 INDEX/MATCH + ACD waves A–D (VERIFIED); absent on LPR |

## Status vocabulary

DESIGN ONLY · IMPLEMENTED · INTEGRATED · OPERATIONAL · NOT OPERATIONAL

## URL inventory (JAVA)

| App | Name/route | URL | Source pattern | Roles | Status | Limitations | Tip |
| --- | --- | --- | --- | --- | --- | --- | --- |
| ERP Next.js | /access-denied | /access-denied | `frontend/src/app/**/access-denied/page.tsx` | Public or post-auth | IMPLEMENTED | Auth/public | `b7822ca1` |
| ERP Next.js | /college | /college | `frontend/src/app/**/college/page.tsx` | Varies | IMPLEMENTED route | See FE tree | `b7822ca1` |
| ERP Next.js | /college/academic-analytics | /college/academic-analytics | `frontend/src/app/**/college/academic-analytics/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/academic-calendar | /college/academic-calendar | `frontend/src/app/**/college/academic-calendar/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/access | /college/access | `frontend/src/app/**/college/access/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/access/approvals | /college/access/approvals | `frontend/src/app/**/college/access/approvals/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/access/assignments | /college/access/assignments | `frontend/src/app/**/college/access/assignments/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/access/assignments/[id] | /college/access/assignments/[id] | `frontend/src/app/**/college/access/assignments/[id]/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/access/audit | /college/access/audit | `frontend/src/app/**/college/access/audit/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/access/catalogue | /college/access/catalogue | `frontend/src/app/**/college/access/catalogue/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/access/delegations | /college/access/delegations | `frontend/src/app/**/college/access/delegations/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/access/effective | /college/access/effective | `frontend/src/app/**/college/access/effective/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/access/request | /college/access/request | `frontend/src/app/**/college/access/request/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/access/review | /college/access/review | `frontend/src/app/**/college/access/review/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/account-provisioning | /college/account-provisioning | `frontend/src/app/**/college/account-provisioning/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/admissions | /college/admissions | `frontend/src/app/**/college/admissions/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/admissions/applications/[id] | /college/admissions/applications/[id] | `frontend/src/app/**/college/admissions/applications/[id]/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/admissions/approvals | /college/admissions/approvals | `frontend/src/app/**/college/admissions/approvals/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/admissions/intakes | /college/admissions/intakes | `frontend/src/app/**/college/admissions/intakes/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/admissions/offers | /college/admissions/offers | `frontend/src/app/**/college/admissions/offers/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/assessments | /college/assessments | `frontend/src/app/**/college/assessments/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/attendance | /college/attendance | `frontend/src/app/**/college/attendance/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/audit | /college/audit | `frontend/src/app/**/college/audit/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/batches | /college/batches | `frontend/src/app/**/college/batches/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/courses | /college/courses | `frontend/src/app/**/college/courses/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/curricula | /college/curricula | `frontend/src/app/**/college/curricula/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/departments | /college/departments | `frontend/src/app/**/college/departments/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/directory | /college/directory | `frontend/src/app/**/college/directory/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/directory/account-links | /college/directory/account-links | `frontend/src/app/**/college/directory/account-links/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/directory/corrections | /college/directory/corrections | `frontend/src/app/**/college/directory/corrections/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/directory/faculty | /college/directory/faculty | `frontend/src/app/**/college/directory/faculty/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/directory/history | /college/directory/history | `frontend/src/app/**/college/directory/history/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/directory/quality | /college/directory/quality | `frontend/src/app/**/college/directory/quality/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/directory/students | /college/directory/students | `frontend/src/app/**/college/directory/students/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/directory/students/[id] | /college/directory/students/[id] | `frontend/src/app/**/college/directory/students/[id]/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/documents | /college/documents | `frontend/src/app/**/college/documents/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/enrollment | /college/enrollment | `frontend/src/app/**/college/enrollment/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/faculty | /college/faculty | `frontend/src/app/**/college/faculty/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/governance | /college/governance | `frontend/src/app/**/college/governance/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/guardians | /college/guardians | `frontend/src/app/**/college/guardians/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/integrations | /college/integrations | `frontend/src/app/**/college/integrations/page.tsx` | Allowlist CADM08 | OPERATIONAL (DEV REPORTED) | CADM-08; R04/R05 allowlist | `b7822ca1` |
| ERP Next.js | /college/learning-resources | /college/learning-resources | `frontend/src/app/**/college/learning-resources/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/lifecycle | /college/lifecycle | `frontend/src/app/**/college/lifecycle/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/profile | /college/profile | `frontend/src/app/**/college/profile/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/reports | /college/reports | `frontend/src/app/**/college/reports/page.tsx` | Allowlist CADM06 | OPERATIONAL (DEV constrained REPORTED) | CADM-06 empty catalogue | `b7822ca1` |
| ERP Next.js | /college/resources | /college/resources | `frontend/src/app/**/college/resources/page.tsx` | Allowlist CADM05 | OPERATIONAL (DEV REPORTED) | CADM-05; rooms HELD | `b7822ca1` |
| ERP Next.js | /college/resources/campuses/[id] | /college/resources/campuses/[id] | `frontend/src/app/**/college/resources/campuses/[id]/page.tsx` | Allowlist CADM05 | OPERATIONAL (DEV REPORTED) | CADM-05; rooms HELD | `b7822ca1` |
| ERP Next.js | /college/security | /college/security | `frontend/src/app/**/college/security/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/students | /college/students | `frontend/src/app/**/college/students/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/subjects | /college/subjects | `frontend/src/app/**/college/subjects/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/timetable | /college/timetable | `frontend/src/app/**/college/timetable/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/users | /college/users | `frontend/src/app/**/college/users/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/users/[id] | /college/users/[id] | `frontend/src/app/**/college/users/[id]/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/users/[id]/action | /college/users/[id]/action | `frontend/src/app/**/college/users/[id]/action/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/users/history | /college/users/history | `frontend/src/app/**/college/users/history/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/users/invite | /college/users/invite | `frontend/src/app/**/college/users/invite/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/users/list | /college/users/list | `frontend/src/app/**/college/users/list/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /college/users/roles | /college/users/roles | `frontend/src/app/**/college/users/roles/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /faculty | /faculty | `frontend/src/app/**/faculty/page.tsx` | Varies | IMPLEMENTED route | See FE tree | `b7822ca1` |
| ERP Next.js | /faculty/advisees | /faculty/advisees | `frontend/src/app/**/faculty/advisees/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /faculty/attendance | /faculty/attendance | `frontend/src/app/**/faculty/attendance/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /faculty/roster | /faculty/roster | `frontend/src/app/**/faculty/roster/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /faculty/sessions | /faculty/sessions | `frontend/src/app/**/faculty/sessions/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /faculty/timetable | /faculty/timetable | `frontend/src/app/**/faculty/timetable/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /guardian/linked-views | /guardian/linked-views | `frontend/src/app/**/guardian/linked-views/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution | /institution | `frontend/src/app/**/institution/page.tsx` | Varies | IMPLEMENTED route | See FE tree | `b7822ca1` |
| ERP Next.js | /institution/access | /institution/access | `frontend/src/app/**/institution/access/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/access/delegations | /institution/access/delegations | `frontend/src/app/**/institution/access/delegations/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/access/profiles/[id] | /institution/access/profiles/[id] | `frontend/src/app/**/institution/access/profiles/[id]/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/access/requests | /institution/access/requests | `frontend/src/app/**/institution/access/requests/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/access/reviews | /institution/access/reviews | `frontend/src/app/**/institution/access/reviews/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/analytics | /institution/analytics | `frontend/src/app/**/institution/analytics/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/billing | /institution/billing | `frontend/src/app/**/institution/billing/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/colleges | /institution/colleges | `frontend/src/app/**/institution/colleges/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/colleges/[id] | /institution/colleges/[id] | `frontend/src/app/**/institution/colleges/[id]/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/colleges/new | /institution/colleges/new | `frontend/src/app/**/institution/colleges/new/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/configuration/delegations | /institution/configuration/delegations | `frontend/src/app/**/institution/configuration/delegations/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/governance | /institution/governance | `frontend/src/app/**/institution/governance/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/lifecycle | /institution/lifecycle | `frontend/src/app/**/institution/lifecycle/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/operations | /institution/operations | `frontend/src/app/**/institution/operations/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/profile | /institution/profile | `frontend/src/app/**/institution/profile/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /institution/security | /institution/security | `frontend/src/app/**/institution/security/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /login | /login | `frontend/src/app/**/login/page.tsx` | Public or post-auth | IMPLEMENTED | Auth/public | `b7822ca1` |
| ERP Next.js | /platform | /platform | `frontend/src/app/**/platform/page.tsx` | Varies | IMPLEMENTED route | See FE tree | `b7822ca1` |
| ERP Next.js | /platform/analytics | /platform/analytics | `frontend/src/app/**/platform/analytics/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/analytics/audit | /platform/analytics/audit | `frontend/src/app/**/platform/analytics/audit/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/audit | /platform/audit | `frontend/src/app/**/platform/audit/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/billing | /platform/billing | `frontend/src/app/**/platform/billing/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/billing/audit | /platform/billing/audit | `frontend/src/app/**/platform/billing/audit/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/configuration | /platform/configuration | `frontend/src/app/**/platform/configuration/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/configuration/[key] | /platform/configuration/[key] | `frontend/src/app/**/platform/configuration/[key]/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/configuration/delegations | /platform/configuration/delegations | `frontend/src/app/**/platform/configuration/delegations/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/configuration/diagnostics | /platform/configuration/diagnostics | `frontend/src/app/**/platform/configuration/diagnostics/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/configuration/drafts | /platform/configuration/drafts | `frontend/src/app/**/platform/configuration/drafts/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/configuration/policies | /platform/configuration/policies | `frontend/src/app/**/platform/configuration/policies/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/configuration/versions | /platform/configuration/versions | `frontend/src/app/**/platform/configuration/versions/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/governance | /platform/governance | `frontend/src/app/**/platform/governance/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/governance/audit | /platform/governance/audit | `frontend/src/app/**/platform/governance/audit/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity | /platform/identity | `frontend/src/app/**/platform/identity/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/catalog-changes | /platform/identity/catalog-changes | `frontend/src/app/**/platform/identity/catalog-changes/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/delegations | /platform/identity/delegations | `frontend/src/app/**/platform/identity/delegations/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/evidence | /platform/identity/evidence | `frontend/src/app/**/platform/identity/evidence/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/governance | /platform/identity/governance | `frontend/src/app/**/platform/identity/governance/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/grant-queue | /platform/identity/grant-queue | `frontend/src/app/**/platform/identity/grant-queue/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/handover | /platform/identity/handover | `frontend/src/app/**/platform/identity/handover/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/matrix | /platform/identity/matrix | `frontend/src/app/**/platform/identity/matrix/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/profiles | /platform/identity/profiles | `frontend/src/app/**/platform/identity/profiles/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/profiles/[id] | /platform/identity/profiles/[id] | `frontend/src/app/**/platform/identity/profiles/[id]/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/register | /platform/identity/register | `frontend/src/app/**/platform/identity/register/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/registrations | /platform/identity/registrations | `frontend/src/app/**/platform/identity/registrations/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/requests | /platform/identity/requests | `frontend/src/app/**/platform/identity/requests/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/reviews | /platform/identity/reviews | `frontend/src/app/**/platform/identity/reviews/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/identity/technical | /platform/identity/technical | `frontend/src/app/**/platform/identity/technical/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/institutes | /platform/institutes | `frontend/src/app/**/platform/institutes/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/institutes/[id] | /platform/institutes/[id] | `frontend/src/app/**/platform/institutes/[id]/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/institutes/new | /platform/institutes/new | `frontend/src/app/**/platform/institutes/new/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/lifecycle | /platform/lifecycle | `frontend/src/app/**/platform/lifecycle/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/operations | /platform/operations | `frontend/src/app/**/platform/operations/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/security | /platform/security | `frontend/src/app/**/platform/security/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /platform/security/audit | /platform/security/audit | `frontend/src/app/**/platform/security/audit/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /reset-password | /reset-password | `frontend/src/app/**/reset-password/page.tsx` | Public or post-auth | IMPLEMENTED | Auth/public | `b7822ca1` |
| ERP Next.js | / | / | `frontend/src/app/**//page.tsx` | Public or post-auth | IMPLEMENTED | Auth/public | `b7822ca1` |
| ERP Next.js | /student | /student | `frontend/src/app/**/student/page.tsx` | Varies | IMPLEMENTED route | See FE tree | `b7822ca1` |
| ERP Next.js | /student/address | /student/address | `frontend/src/app/**/student/address/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /student/admissions | /student/admissions | `frontend/src/app/**/student/admissions/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /student/corrections | /student/corrections | `frontend/src/app/**/student/corrections/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /student/documents | /student/documents | `frontend/src/app/**/student/documents/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /student/enrollment | /student/enrollment | `frontend/src/app/**/student/enrollment/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /student/guardians | /student/guardians | `frontend/src/app/**/student/guardians/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /student/lifecycle | /student/lifecycle | `frontend/src/app/**/student/lifecycle/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |
| ERP Next.js | /student/timetable | /student/timetable | `frontend/src/app/**/student/timetable/page.tsx` | See nav-config | IMPLEMENTED route (ops REPORTED per module) | See module register + demos | `b7822ca1` |

## Nav roles (VERIFIED on JAVA)

`platform_admin`, `system_admin`, `auditor`, `institution_admin`, `college_admin`, `registrar`, `principal`, `dean`, `hod`, `coordinator`, `faculty`, `student`.  
LPR/HEAD nav collapses to four roles only. Guardian page `/guardian/linked-views` exists; **no dedicated `/guardian/*` middleware prefix guard** on JAVA (PARTIAL).

## Middleware highlights (JAVA — VERIFIED inspection)

- CADM allowlists (empty = deny): `CAMPX_CADM04`→directory, `05`→resources, `06`→reports, `07`→audit-compliance, `08`→integrations.
- Partial college desks for R31/R05/R08/R07/R09; R03 institution path separate from R04.
- Root role redirects (e.g. R31→`/college/lifecycle`, R05→`/college/profile`).

## Critical conflicts

| Route | Issue |
| --- | --- |
| `/college/audit-compliance` | Nav exists; page+service ABSENT |
| `/college/resources` rooms tabs | HELD (CADM-05) |
| `/college/learning-resources` vs `/college/resources` | Distinct ACD-08 vs CADM-05 — registry historically conflated |
| `/college/faculty` | Residual `@/lib/db` |
| `/` public vs login | LPR vs JAVA middleware |

## BFF handlers

191 under `frontend/src/app/api/**` on JAVA (16 on LPR). Prefer Gateway proxy; residual direct SQL listed in security audit.
