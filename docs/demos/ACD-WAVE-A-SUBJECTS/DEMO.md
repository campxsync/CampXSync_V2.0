# DEMO EVIDENCE REPORT: ACD-WAVE-A-SUBJECTS

**Story Title:** College Subjects desk — Wave A headed demo
**Execution Timestamp:** 2026-12-05T12:51:39.904Z
**Environment:** Dev Supabase Database (`azulbaxszsqxymqmlwfe`), Local Stack (API Gateway: 8080, Next.js: 3000)

---

## 1. Acceptance Criteria Table

| # | Checkpoint / Criterion | Status | Evidence |
|---|---|:---:|---|
| 1 | **Authenticate College Admin**<br>College Admin opens a development test session and lands on the Subjects desk | **PASS** | [`screenshots/01_authenticate_college_admin.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-SUBJECTS/screenshots/01_authenticate_college_admin.png ) |
| 2 | **Subjects Desk Loaded**<br>Subjects heading renders for the college desk | **PASS** | [`screenshots/02_subjects_desk_loaded.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-SUBJECTS/screenshots/02_subjects_desk_loaded.png ) |
| 3 | **Manager Visible**<br>Subjects manager surface is present | **PASS** | [`screenshots/03_manager_visible.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-SUBJECTS/screenshots/03_manager_visible.png ) |
| 4 | **Table Visible**<br>Subjects table is visible (seeded or empty state) | **PASS** | [`screenshots/04_table_visible.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-SUBJECTS/screenshots/04_table_visible.png ) |
| 5 | **Search Interaction**<br>Operator types into the subjects search field | **PASS** | [`screenshots/05_search_interaction.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-SUBJECTS/screenshots/05_search_interaction.png ) |
| 6 | **Open Create Form**<br>Operator opens the create-subject form | **PASS** | [`screenshots/06_open_create_form.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-SUBJECTS/screenshots/06_open_create_form.png ) |
| 7 | **Fill Subject Code**<br>Enter a new subject code for create attempt | **PASS** | [`screenshots/07_fill_subject_code.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-SUBJECTS/screenshots/07_fill_subject_code.png ) |
| 8 | **Fill Subject Name**<br>Enter a subject name for create attempt | **PASS** | [`screenshots/08_fill_subject_name.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-SUBJECTS/screenshots/08_fill_subject_name.png ) |
| 9 | **Submit Create**<br>Submit create; R04 temporary desk may succeed via deviation or show denied/error for write | **PASS** | [`screenshots/09_submit_create.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-SUBJECTS/screenshots/09_submit_create.png ) |
| 10 | **Post-Create UI State**<br>After create, denied banner, error alert, or refreshed table remains visible | **PASS** | [`screenshots/10_post_create_ui_state.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-SUBJECTS/screenshots/10_post_create_ui_state.png ) |
| 11 | **DB Seed Still Present**<br>Seeded Wave A demo subject remains readable in DEV under the test tenant | **PASS** | [`screenshots/11_db_seed_still_present.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-SUBJECTS/screenshots/11_db_seed_still_present.png ) |

---

## 2. Test Accounts & Personas


---

## 3. Demo Records Created

- **Tag:** `DEMO-ACD-WAVE-A-SUBJECTS-083734`

---

## 4. Performance & Timings

- **Authenticate College Admin:** 4146 ms (Target <= 1500 ms: **WARN**)

---

## 5. Artifact Links

- **Video Recording:** [demo.webm](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-SUBJECTS/demo.webm)
- **Screenshots:** [screenshots/](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-SUBJECTS/screenshots)
