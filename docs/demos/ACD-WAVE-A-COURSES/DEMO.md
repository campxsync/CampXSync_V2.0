# DEMO EVIDENCE REPORT: ACD-WAVE-A-COURSES

**Story Title:** College Courses desk — Wave A headed demo
**Execution Timestamp:** 2026-12-05T12:50:13.619Z
**Environment:** Dev Supabase Database (`azulbaxszsqxymqmlwfe`), Local Stack (API Gateway: 8080, Next.js: 3000)

---

## 1. Acceptance Criteria Table

| # | Checkpoint / Criterion | Status | Evidence |
|---|---|:---:|---|
| 1 | **Authenticate College Admin**<br>College Admin opens a development test session and lands on the Courses desk | **PASS** | [`screenshots/01_authenticate_college_admin.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-COURSES/screenshots/01_authenticate_college_admin.png ) |
| 2 | **Courses Desk Loaded**<br>Courses heading and manager render for the college desk | **PASS** | [`screenshots/02_courses_desk_loaded.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-COURSES/screenshots/02_courses_desk_loaded.png ) |
| 3 | **Manager Visible**<br>Courses manager surface is present with search and table | **PASS** | [`screenshots/03_manager_visible.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-COURSES/screenshots/03_manager_visible.png ) |
| 4 | **Table Visible**<br>Courses table is visible (seeded or empty state) | **PASS** | [`screenshots/04_table_visible.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-COURSES/screenshots/04_table_visible.png ) |
| 5 | **Search Interaction**<br>Operator types into the courses search field | **PASS** | [`screenshots/05_search_interaction.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-COURSES/screenshots/05_search_interaction.png ) |
| 6 | **Open Create Form**<br>Operator opens the create-course form | **PASS** | [`screenshots/06_open_create_form.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-COURSES/screenshots/06_open_create_form.png ) |
| 7 | **Fill Course Code**<br>Enter a new course code for create attempt | **PASS** | [`screenshots/07_fill_course_code.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-COURSES/screenshots/07_fill_course_code.png ) |
| 8 | **Fill Course Name**<br>Enter a course name for create attempt | **PASS** | [`screenshots/08_fill_course_name.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-COURSES/screenshots/08_fill_course_name.png ) |
| 9 | **Submit Create**<br>Submit create; R04 temporary desk may succeed via deviation or show denied/error for write | **PASS** | [`screenshots/09_submit_create.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-COURSES/screenshots/09_submit_create.png ) |
| 10 | **Post-Create UI State**<br>After create, either denied banner, validation/error alert, or refreshed table remains visible | **PASS** | [`screenshots/10_post_create_ui_state.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-COURSES/screenshots/10_post_create_ui_state.png ) |
| 11 | **DB Seed Still Present**<br>Seeded Wave A demo course remains readable in DEV under the test tenant | **PASS** | [`screenshots/11_db_seed_still_present.png`](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-COURSES/screenshots/11_db_seed_still_present.png ) |

---

## 2. Test Accounts & Personas


---

## 3. Demo Records Created

- **Tag:** `DEMO-ACD-WAVE-A-COURSES-992146`

---

## 4. Performance & Timings

- **Authenticate College Admin:** 8748 ms (Target <= 1500 ms: **WARN**)

---

## 5. Artifact Links

- **Video Recording:** [demo.webm](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-COURSES/demo.webm)
- **Screenshots:** [screenshots/](file://D:/CampXSync/CampXSync_V2.0/docs/demos/ACD-WAVE-A-COURSES/screenshots)
