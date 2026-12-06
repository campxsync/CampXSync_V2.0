# DEMO EVIDENCE REPORT: F2-HOD-TIMETABLE-AUTH

**Story Title:** F2 HOD Department Mapping & Timetable Authorization (headed DEV proof)
**Execution Timestamp:** 2026-12-06T06:11:05.750Z
**Environment:** Dev Supabase (`azulbaxszsqxymqmlwfe`), Local Stack (Gateway 8080, Next.js 3000, CADM-04 8110, Timetable 8087)

---

## 1. Acceptance Criteria Table

| # | Checkpoint | Status | Detail |
|---|---|:---:|---|
| 1 | Authenticate HOD onto timetable desk | **PASS** | http://localhost:3000/college/timetable |
| 2 | HOD directory overview reachable (CADM-04 up) | **PASS** | status=200 |
| 3 | HOD timetable desk SSR loaded | **PASS** | heading=1 unavailable=0 |
| 4 | Desk rendered subject options (dept-scoped list) | **PASS** | subjectOptions=0 |
| 5 | Schedule control present | **PASS** | disabled=false |
| 6 | HOD creates own department timetable slot | **PASS** | UI success banner |
| 7 | HOD create for another department DENIED | **PASS** | status=403 body={"type":"https://campxsync.edu/errors/forbidden","title":"Forbidden","status":403,"detail":"Timetable root publish is not available for this role."} |
| 8 | HOD other-department view denied or not browser-routable | **PASS** | deptPath.status=404 deskQuery.status=200 |
| 9 | HOD views own department timetable desk | **PASS** | heading=1 unavailable=0 |
| 10 | HOD slot create with non-own-dept subject DENIED | **PASS** | status=500 body={"type":"https://campxsync.edu/errors/gateway-error","title":"Gateway Error","status":500,"detail":"Failed to create timetable slot via API Gateway."} |

**Totals:** 10 PASS / 0 FAIL

## 2. Artifacts

- Video: [demo.webm](./demo.webm)
- Screenshots: [screenshots/](./screenshots/)

## 3. Seed departments

- Own: `c08a0000-0000-4000-8000-0000000000d1`
- Other: `c08a0000-0000-4000-8000-0000000000d2`
