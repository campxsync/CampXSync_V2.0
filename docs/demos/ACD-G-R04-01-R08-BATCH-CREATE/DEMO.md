# DEMO EVIDENCE REPORT: ACD-G-R04-01-R08-BATCH-CREATE

**Story Title:** G-R04-01 R08 HOD batch create UI → Java PostgreSQL
**Execution Timestamp:** 2026-12-06T05:21:01.416Z
**Environment:** Dev Supabase Database (`azulbaxszsqxymqmlwfe`), Local Stack (API Gateway: 8080, Next.js: 3000)

---

## 1. Acceptance Criteria Table

| # | Checkpoint / Criterion | Status | Evidence |
|---|---|:---:|---|
| 1 | **Authenticate HOD**<br>R08 opens development test session onto Batches desk | **PASS** | [`screenshots/01_authenticate_hod.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R08-BATCH-CREATE/screenshots/01_authenticate_hod.png ) |
| 2 | **Batches Desk Loaded**<br>HOD batches desk loads without HTTP 502 | **PASS** | [`screenshots/02_batches_desk_loaded.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R08-BATCH-CREATE/screenshots/02_batches_desk_loaded.png ) |
| 3 | **Open Create Form**<br>HOD expands New Batch create control | **PASS** | [`screenshots/03_open_create_form.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R08-BATCH-CREATE/screenshots/03_open_create_form.png ) |
| 4 | **Enter Batch Code**<br>Fill unique batch code for PostgreSQL persistence | **PASS** | [`screenshots/04_enter_batch_code.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R08-BATCH-CREATE/screenshots/04_enter_batch_code.png ) |
| 5 | **Enter Batch Name**<br>Fill display name for new cohort | **PASS** | [`screenshots/05_enter_batch_name.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R08-BATCH-CREATE/screenshots/05_enter_batch_name.png ) |
| 6 | **Submit Create**<br>POST /api/college/batches → Gateway → ACD-04 createBatchRelational | **PASS** | [`screenshots/06_submit_create.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R08-BATCH-CREATE/screenshots/06_submit_create.png ) |
| 7 | **Create Success**<br>UI shows persisted create success (not fabricated 200) | **PASS** | [`screenshots/07_create_success.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R08-BATCH-CREATE/screenshots/07_create_success.png ) |
| 8 | **DB Read-back**<br>Confirm acd.batches row for created code | **PASS** | [`screenshots/08_db_read_back.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R08-BATCH-CREATE/screenshots/08_db_read_back.png ) |

---

## 2. Test Accounts & Personas


---

## 3. Demo Records Created

- **Tag:** `DEMO-ACD-G-R04-01-R08-BATCH-CREATE-447795`

---

## 4. Performance & Timings

- **Authenticate HOD:** 4093 ms (Target <= 1500 ms: **WARN**)

---

## 5. Artifact Links

- **Video Recording:** [demo.webm](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R08-BATCH-CREATE/demo.webm)
- **Screenshots:** [screenshots/](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-G-R04-01-R08-BATCH-CREATE/screenshots)
