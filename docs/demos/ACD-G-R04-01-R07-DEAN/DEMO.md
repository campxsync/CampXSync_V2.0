# DEMO EVIDENCE REPORT: ACD-G-R04-01-R07-DEAN

**Story Title:** G-R04-01 R07 Dean academic administration desks
**Execution Timestamp:** 2026-12-05T19:26:12.137Z
**Environment:** Dev Supabase Database (`azulbaxszsqxymqmlwfe`), Local Stack (API Gateway: 8080, Next.js: 3000)

---

## 1. Acceptance Criteria Table

| # | Checkpoint / Criterion | Status | Evidence |
|---|---|:---:|---|
| 1 | **Authenticate Dean**<br>R07 opens development test session onto Attendance desk (distinct from R05 profile-first nav) | **PASS** | [`screenshots/01_authenticate_dean.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R07-DEAN/screenshots/01_authenticate_dean.png ) |
| 2 | **Attendance Desk Loaded**<br>Dean can open college attendance desk (matrix ACD-08 domain admin) | **PASS** | [`screenshots/02_attendance_desk_loaded.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R07-DEAN/screenshots/02_attendance_desk_loaded.png ) |
| 3 | **Open Batches Desk**<br>Dean navigates to batches desk for academic administration | **PASS** | [`screenshots/03_open_batches_desk.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R07-DEAN/screenshots/03_open_batches_desk.png ) |
| 4 | **Batches Desk Loaded**<br>Dean batches desk renders without HTTP 502 / access denial | **PASS** | [`screenshots/04_batches_desk_loaded.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R07-DEAN/screenshots/04_batches_desk_loaded.png ) |
| 5 | **Open Timetable Desk**<br>Dean opens timetable academic administration desk | **PASS** | [`screenshots/05_open_timetable_desk.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R07-DEAN/screenshots/05_open_timetable_desk.png ) |
| 6 | **Timetable Desk Loaded**<br>Dean timetable desk loads via Gateway → ACD-05 | **PASS** | [`screenshots/06_timetable_desk_loaded.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R07-DEAN/screenshots/06_timetable_desk_loaded.png ) |

---

## 2. Test Accounts & Personas


---

## 3. Demo Records Created

- **Tag:** `DEMO-ACD-G-R04-01-R07-DEAN-747230`

---

## 4. Performance & Timings

- **Authenticate Dean:** 8150 ms (Target <= 1500 ms: **WARN**)
- **Open Batches Desk:** 3702 ms (Target <= 1500 ms: **WARN**)
- **Open Timetable Desk:** 7025 ms (Target <= 1500 ms: **WARN**)

---

## 5. Artifact Links

- **Video Recording:** [demo.webm](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R07-DEAN/demo.webm)
- **Screenshots:** [screenshots/](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R07-DEAN/screenshots)
