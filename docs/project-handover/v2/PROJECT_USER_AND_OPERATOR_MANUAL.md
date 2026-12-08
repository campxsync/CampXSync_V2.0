# Project User and Operator Manual

**Scope:** Practical operations for the **available** CampXSync platform.  
**Runtime SoR for desks:** `origin/feature/java-backend-integration` @ `b7822ca19ccaaafce322b71c1270f1bba1878ebb`  
**Landing SoR:** `d7c9cc3f` on `feature/landing-page-redesign`  
**Secrets:** never printed — use approved `.env.audit` / vault.  
**Label:** Commands from `AGENTS.md` / `start_stack.ps1` = **DOCUMENTED**; live execution this audit = **NOT RUN**.

---

## A. Operator prerequisites (DOCUMENTED)

| Tool | Documented version / path notes |
| --- | --- |
| JDK | 1.8 (`C:\Java\jdk` on owner Windows toolkit notes) |
| Maven | 3.9.9 |
| Node.js | v22.14 / npm 10.9.2 (owner notes) |
| PowerShell | Required for `scripts/dev/*.ps1` |
| Supabase project | DEV `azulbaxszsqxymqmlwfe` only |

### Repository setup (suggested)

1. Clone `campxsync/CampXSync_V2.0`.  
2. Check out **`feature/java-backend-integration`** for ERP desks.  
3. Separately inspect LPR for landing if needed.  
4. Configure env files from approved templates — **do not invent values**.

### Start / stop (DOCUMENTED — Windows)

```powershell
powershell -ExecutionPolicy Bypass -File scripts/dev/start_stack.ps1
powershell -ExecutionPolicy Bypass -File scripts/dev/check_stack.ps1
powershell -ExecutionPolicy Bypass -File scripts/dev/stop_stack.ps1
```

Always stop supervisor first (stop script documents respawn behavior).

**Default stack gap (VERIFIED):** `start_stack.ps1` does **not** launch **STM-02 :8094**, **STM-03 :8095**, **STM-05 :8097**, or **ADM-02 :8082** even though Gateway routes them. Start those services manually (or via `restart_service.ps1` if supported) before admissions/enrolment/guardian/legacy college-admin demos. CADM-07 launch is a no-op until the missing module exists.

### Frontend (DOCUMENTED pattern)

```bash
cd frontend && npm install && npm run dev
```

UI typically `:3000`; Gateway `:8080`.

### Health

Per-service health endpoints under `/api/v1/...` — **NOT VERIFIED live here**. Use `check_stack.ps1`.

### Tests (DOCUMENTED; not re-run)

```text
mvn test -pl services/<path>
cd frontend && npx tsc --noEmit
node scripts/demo/run_story_demo.mjs <STORY-ID>
```

---

## B. Login prerequisites (all roles)

1. Reach `/login`.  
2. Use persona from approved vault (platform, institution, college, registrar, principal, HOD, faculty, student).  
3. Expect middleware redirect by resolved role.  
4. Denial → `/access-denied` or desk-specific message.  
5. Production must not enable test-session cookies.

**Troubleshooting:** wrong project URL; expired session; role assignment missing in `iam.role_assignments`; suspended tenant.

---

## C. Cross-module business workflows (evidence-backed)

### C1. Institution & college setup — PARTIAL OPERATIONAL (IADM-01 REPORTED Demo-verified)

| Step | Role | Screen | Action | Expected |
| --- | --- | --- | --- | --- |
| 1 | platform_admin | `/platform/institutes` | List institutes | Tenant list |
| 2 | platform_admin | `/platform/institutes/new` | Onboard | Lifecycle request / steps |
| 3 | institution_admin | `/institution/colleges` | Manage colleges | College records |
| 4 | Dependencies | IADM-01 :8099 via Gateway | — | Gateway up |

**Limitations:** Exact field validation = see IADM-01 stories/reports; not re-demonstrated here.

### C2. User & role provisioning — PARTIAL OPERATIONAL (IADM-03 / CADM-02 / CADM-03 / STM-07 REPORTED)

| Step | Role | Route | Notes |
| --- | --- | --- | --- |
| Platform identity | platform/system admin | `/platform/identity/**` | IADM-03 |
| College users | college_admin / principal / registrar | `/college/users/**` | CADM-02 |
| Access requests | college/institution | `/college/access/**`, `/institution/access/**` | CADM-03 / IADM-03 |
| Student account link | delegated | `/college/account-provisioning` | STM-07 on student-service host |

**Denials:** empty allowlists; SoD rules; cannot self-assign elevated roles (matrix DOCUMENTED).

### C3. Academic structure & courses — PARTIAL OPERATIONAL (ACD-01…04 REPORTED)

Routes: `/college/courses`, `/college/subjects`, `/college/curricula`, `/college/batches`, `/college/departments`.  
Backend ports 8083–8086.  
**Bulk import:** Principal via CADM-08 → ACD-01 bulk validate/commit (REPORTED non-prod).  
**G-R04-01 write cutover:** HELD pending owner.

### C4. Timetable & attendance — PARTIAL OPERATIONAL (ACD-05/06 REPORTED)

| Actor | Routes |
| --- | --- |
| College/HOD/Dean/Principal | `/college/timetable`, `/college/attendance` |
| Faculty | `/faculty`, `/faculty/attendance`, `/faculty/sessions`, `/faculty/timetable` |
| Student | `/student`, `/student/timetable` |

**Known residual:** some report/faculty paths still `@/lib/db` (VERIFIED grep) → architecture deviation.

### C5. Student admission → enrolment → lifecycle → documents — PARTIAL OPERATIONAL (STM REPORTED)

| Stage | Admin routes | Student routes | Ports |
| --- | --- | --- | --- |
| Admissions | `/college/admissions/**` | `/student/admissions` | 8094 |
| Enrolment | `/college/enrollment` | `/student/enrollment` | 8095 |
| Lifecycle | `/college/lifecycle` | `/student/lifecycle` | 8096 |
| Guardians | `/college/guardians` | `/student/guardians` | 8097 |
| Documents | `/college/documents` | `/student/documents` | 8098 |
| Profile/corrections | directory / `/student/corrections` | 8093 |

### C6. Learning resources — PARTIAL (ACD-08)

`/college/learning-resources` → :8090. Depth = see ACD-08 stories; treat as Built in DEV REPORTED not full LMS.

### C7. Examination lifecycle — NOT OPERATIONAL

Schema `exm` only; `examination-services` empty. **Unavailable** — do not invent steps.

### C8. Fee & finance — NOT OPERATIONAL

Schemas `fin/tax/bud/pay` only. **Unavailable.**

### C9. HR / employee — NOT OPERATIONAL / BLOCKED

FAC-01 empty; CADM-04 faculty fail-closed; owner default do-not-build HRM-01 (2026-12-05). Faculty MVP attendance desks exist separately.

### C10. Communication / announcements — NOT OPERATIONAL

`cam` schema; communication-services empty.

### C11. Reporting & analytics — PARTIAL

| Desk | Route | Reality |
| --- | --- | --- |
| College reports CADM-06 | `/college/reports` | Empty real catalogue; synthetic DEV; export denied |
| Academic analytics ACD-10 | `/college/academic-analytics` | Built DEV REPORTED |
| Platform analytics IADM-06 | platform ops/analytics routes | Demo-verified REPORTED |

### C12. Audit & compliance — NOT OPERATIONAL (CADM-07)

Nav may show `/college/audit-compliance` → **404 / missing**. Platform audit via IADM-08 / `/platform/audit` paths — use those, not CADM-07. College audit log `/college/audit` may exist separately (IMPLEMENTED route) — confirm backend before demo.

### C13. Data imports & integrations — PARTIAL (CADM-08)

`/college/integrations` — R04/R05 allowlist non-prod; R05 course catalogue import; R31 denied; export disabled; historySave non-prod only.

---

## D. Screen-level operating cards (high-traffic operational)

For each: prerequisites = logged-in role on allowlist + Gateway + owning service up.

### D1. Login `/login`

Purpose: authenticate. Fields: email, password. Success: role home. Failure: auth error. No secrets in logs.

### D2. Platform institutes `/platform/institutes`

Role: platform_admin. Purpose: tenant lifecycle. Actions: list/open/onboard. Dependency: IADM-01 :8099.

### D3. College profile `/college/profile`

Roles: college_admin, principal. CADM-01 :8107. Edit within policy; history per CADM-01 reports.

### D4. User administration `/college/users`

Roles: college_admin, principal, registrar (view rules). CADM-02 :8108. Invite/list/detail/actions — follow CADM-02 headed evidence for exact buttons.

### D5. Campus resources `/college/resources`

Allowlist CADM05. Search campuses; open detail. Rooms/decommissioned **HELD**. Expect honest unavailable states.

### D6. College reports `/college/reports`

Allowlist CADM06. Expect empty catalogue; optional synthetic; export denial; history metadata.

### D7. Integrations `/college/integrations`

Allowlist CADM08 R04,R05. R05 import path; R04 manage denial for catalogue import; history metadata if enabled.

### D8. Faculty take attendance `/faculty/attendance`

Faculty role. Mark session attendance via ACD-06 path when integrated. Validate session ownership. Errors: 403 outside assignment.

### D9. Student my attendance `/student`

Student self-read. Dependency STM/ACD paths; residual SQL possible on some student pages — operators should prefer Gateway-backed builds.

### D10. DESIGN ONLY / NOT OPERATIONAL callouts

- Stitch HTML under `docs/design/stitch/**` without matching ops → DESIGN ONLY.  
- `/college/audit-compliance` → NOT OPERATIONAL.  
- Finance/exam/mobile → unavailable.

---

## E. Troubleshooting matrix

| Symptom | Likely cause | Action |
| --- | --- | --- |
| 404 on ERP desk | On LPR branch | Checkout JAVA tip |
| 404 audit-compliance | CADM-07 missing | Expected; use platform audit |
| Immediate desk deny | Empty allowlist | Set DEV allowlist env only |
| BFF 502 | Gateway/service down | start_stack / restart_service |
| Import fails | REAL_FLOWS off / ACD-01 down / rate limit | Enable flags; check :8083/:8080 |
| Cross-college data | Should never happen | STOP — security incident |
| Connected to ekspah… | FORBIDDEN | Disconnect immediately |

---

## F. Shutdown

Use `stop_stack.ps1`; stop Next dev server; do not leave supervisors running.

---

## G. What this manual does not claim

No TEST-VERIFIED live runs this session. Field-level validation details live in per-module story CSVs and headed RESULTS.json — consult those for pixel-exact UI contracts.
