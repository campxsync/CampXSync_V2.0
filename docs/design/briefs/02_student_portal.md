# Brief — Student portal (R25)

## 1. Screens & roles
All `/student*` routes — Student (R25) only (middleware). Screens: home, timetable, admissions, enrollment, lifecycle, guardians, documents, address, corrections.

## 2. State matrix
| State | Survive |
|---|---|
| normal | Dashboard widgets + account link status from API |
| empty | `student-dashboard-empty`, `student-courses-empty`, notifications empty, docs empty patterns |
| error | `student-dashboard-error`, lifecycle error msgs |
| unavailable | `student-account-link-status-unavailable` |
| loading | Existing loading affordances |

## 3. Must not show
- Invented fee/attendance KPIs not returned by API
- Admin desks / export controls
- Fake classmate lists

## 4. Must keep labels
- Existing account-link / document consent / signed-URL section copy
- Any DEMO notices if present on a given page (do not invent new ones)

## 5. Selector contract (non-exhaustive; films use these)
`student-dashboard`, `student-skip-nav`, `student-dashboard-widgets`, `student-profile-panel`, `student-dashboard-heading`, `student-profile-summary`, `student-dashboard-error`, `student-dashboard-empty`, `student-account-link-status`, `student-account-link-status-value`, `student-account-link-portal-access`, `student-account-link-status-unavailable`, `student-portal-summaries`, `student-document-summary`, `student-document-summary-link`, `student-notifications`, `student-notifications-empty`, `student-dashboard-kpis`, `student-courses-panel`, `student-courses-empty`, plus STM-06 document selectors (`student-documents-*`, `docs-*`) and lifecycle selectors (`lifecycle-*`)

## 6. Data rule
Stitch “Alex Rivera” samples are rejected for product code; only API / marked DEMO.

**Evidence:** `docs/student-dashboard/evidence/`; `docs/demos/STM-*`; Stitch portal shell `b59a6b3f376e417ca54b0ca9dc6804e6`.
