# Brief — Faculty portal (R32 / R10)

## 1. Screens & roles
`/faculty`, `/faculty/attendance`, `/sessions`, `/timetable`, `/advisees`, `/roster` — Faculty Advisor (R32 / R10).

## 2. State matrix
normal / empty / loading / error — preserve existing empty and error copy on each desk. No product-wide DEMO banner unless already present.

## 3. Must not show
College Admin controls; student PII beyond advisee scope; invented section KPIs.

## 4. Must keep labels
Existing advisee / attendance desk labels and aria used by films.

## 5. Selector contract
Preserve all `data-testid` under `frontend/src/app/(dashboard)/faculty/**` (≈30). Login quick link targets advisees path.

## 6. Data rule
DEMO placeholders only in design mocks.

**Evidence:** STM advisee demos; trial `docs/trial/screenshots/login_redesign/05_faculty_dashboard.png`.
