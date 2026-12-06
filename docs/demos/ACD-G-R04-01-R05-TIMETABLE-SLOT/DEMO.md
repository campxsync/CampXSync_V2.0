# DEMO EVIDENCE REPORT: ACD-G-R04-01-R05-TIMETABLE-SLOT

**Story Title:** G-R04-01 R05 Principal creates a timetable slot (final readiness E3)
**Execution Timestamp:** 2026-12-06T05:21:29.700Z
**Environment:** Dev Supabase Database (`azulbaxszsqxymqmlwfe`), Local Stack (API Gateway: 8080, Next.js: 3000)

---

## 1. Acceptance Criteria Table

| # | Checkpoint / Criterion | Status | Evidence |
|---|---|:---:|---|
| 1 | **Authenticate Principal**<br>R05 Principal opens development test session onto Timetable desk | **PASS** | [`screenshots/01_authenticate_principal.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/screenshots/01_authenticate_principal.png ) |
| 2 | **Timetable Desk Loaded**<br>Principal can view college timetable desk via Gateway desk bootstrap | **PASS** | [`screenshots/02_timetable_desk_loaded.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/screenshots/02_timetable_desk_loaded.png ) |
| 3 | **Schedule Control Enabled**<br>Schedule Class Slot enabled for R05 (version + subjects + faculty) | **PASS** | [`screenshots/03_schedule_control_enabled.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/screenshots/03_schedule_control_enabled.png ) |
| 4 | **Open Schedule Form**<br>Principal opens Schedule Class Slot form | **PASS** | [`screenshots/04_open_schedule_form.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/screenshots/04_open_schedule_form.png ) |
| 5 | **Set Day Saturday**<br>Saturday 09:00–10:00 — free window (avoids 409 conflict with prior demo slots) | **PASS** | [`screenshots/05_set_day_saturday.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/screenshots/05_set_day_saturday.png ) |
| 6 | **Set Start Time**<br>Free start time for Principal slot | **PASS** | [`screenshots/06_set_start_time.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/screenshots/06_set_start_time.png ) |
| 7 | **Set End Time**<br>End time after start for Principal slot | **PASS** | [`screenshots/07_set_end_time.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/screenshots/07_set_end_time.png ) |
| 8 | **Submit Slot Create**<br>POST /api/college/timetable/entries → Gateway → acd09 schedule write | **PASS** | [`screenshots/08_submit_slot_create.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/screenshots/08_submit_slot_create.png ) |
| 9 | **Slot Create Success**<br>UI shows persisted create success (not fabricated 200) | **PASS** | [`screenshots/09_slot_create_success.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/screenshots/09_slot_create_success.png ) |
| 10 | **DB Read-back**<br>Confirm acd.timetable_entries row for demo version | **PASS** | [`screenshots/10_db_read_back.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/screenshots/10_db_read_back.png ) |

---

## 2. Test Accounts & Personas


---

## 3. Demo Records Created

- **Tag:** `DEMO-ACD-G-R04-01-R05-TIMETABLE-SLOT-475624`

---

## 4. Performance & Timings

- **Authenticate Principal:** 2598 ms (Target <= 1500 ms: **WARN**)

---

## 5. Artifact Links

- **Video Recording:** [demo.webm](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/demo.webm)
- **Screenshots:** [screenshots/](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R05-TIMETABLE-SLOT/screenshots)
