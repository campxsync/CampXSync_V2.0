# CADM-04 Stitch Design & Alignment Report (US-051)

**Stitch project:** `3024790166199577805` (CADM-04 Administrative Directory)  
**Design system:** `assets/ede9436e3a8342debc7132e4c66b13f2` Academic Enterprise Administration (`#F4F7FB` canvas, `#1F6FEB` primary)  
**Status:** `Partial` — Stitch pack generated and downloaded (`code.html` + `screen.png` for 7 screens); live Next.js routes implemented and `tsc --noEmit` green; 1440x900 live-vs-design screenshot comparison pending live stack startup.

| Stitch Folder | Screen | Live Route | Design Match Notes |
|---|---|---|---|
| `s01_directory_overview` | Administrative Directory Overview | `/college/directory` | Matches left nav, KPI cards, quick search (min 2 chars), and HRM-01 HELD indicator. |
| `s02_student_directory` | Student Directory | `/college/directory/students` | Matches T1/T2 table, Source/Freshness/No-Export badges, page-size selector (25/50/100). |
| `s03_student_detail` | Student Directory Detail | `/college/directory/students/[id]` | Matches 2-column read-only layout, T3/T4 suppressed banner, and referral/link action links. |
| `cadm_faculty_directory` (legacy) | Faculty Directory (HELD) | `/college/directory/faculty` | Fail-closed HRM-01 HELD banner and disabled search input. |
| `s05_quality_queue` | Data Quality Queue | `/college/directory/quality` | Matches status filter pills, raise-finding form, and no-auto-merge banner. |
| `s06_corrections` | Correction Referrals | `/college/directory/corrections` | Matches `REFERRAL_RECORDED` guided handoff banner and referral table. |
| `s07_account_links` | Account Link Requests | `/college/directory/account-links` | Matches SoD notice, link request form, and independent review actions. |
| `s08_person_history` | Person History | `/college/directory/history` | Matches subject filter, transition timeline, and shared `audit.events` ID column. |
