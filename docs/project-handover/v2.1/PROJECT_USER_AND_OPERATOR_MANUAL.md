# Project User and Operator Manual (V2.1)

**Inspection date:** 2026-12-08 · Tip `7568a4d723808aa1fb9f2c4bad3dd90541bad152` · Docs-only · No invent · No secrets  


## How to use this manual

- **Operational / REPORTED desks:** follow cards below.  
- **Field-level labels:** where NOT VERIFIED, use linked stitch/demo docs — do not invent.  
- **Unavailable domains:** §Z only.

## A. Stack operations (DOCUMENTED — not re-run here)

```powershell
powershell -ExecutionPolicy Bypass -File scripts/dev/start_stack.ps1
powershell -ExecutionPolicy Bypass -File scripts/dev/check_stack.ps1
powershell -ExecutionPolicy Bypass -File scripts/dev/stop_stack.ps1
```

**Manual launches required for full STM:** :8094 admissions, :8095 enrollment, :8097 guardians, :8082 legacy college-admin.  
**CADM-07 launch:** no-ops (module missing).  
Frontend: `cd frontend && npm run dev` → :3000.

## B. Login

### Login

| | |
| --- | --- |
| **URL** | `/login` |
| **Role** | Any provisioned persona |
| **Purpose** | Authenticate via Supabase |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | 1) Open /login 2) Enter vault email/password 3) Submit |
| **Success** | Redirect to role home (JAVA middleware role map) |
| **Denied / empty** | Auth error; suspended tenant; no role |
| **Dependencies** | Supabase Auth |
| **Limitations** | Test session must stay off in production |
| **Evidence** | login/page.tsx VERIFIED |



## C. Platform administration (IADM — REPORTED Demo-verified)

### Institutes

| | |
| --- | --- |
| **URL** | `/platform/institutes` |
| **Role** | platform_admin |
| **Purpose** | Tenant lifecycle list |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Open Institutes; select or onboard via /platform/institutes/new |
| **Success** | Institute list / onboarding flow |
| **Denied / empty** | Non-platform roles denied |
| **Dependencies** | IADM-01 :8099 |
| **Limitations** | Exact field matrix in IADM-01 stories |
| **Evidence** | Registry + IADM01 reports REPORTED |



### Platform configuration

| | |
| --- | --- |
| **URL** | `/platform/configuration` |
| **Role** | platform_admin / auditor (read paths) |
| **Purpose** | Catalogue, drafts, policies, versions |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Navigate configuration sub-routes per nav |
| **Success** | Config desk loads |
| **Denied / empty** | Narrowed for R02/R28 |
| **Dependencies** | IADM-02 :8100 |
| **Limitations** | See IADM-02 headed demos |
| **Evidence** | REPORTED |



### Identity & access

| | |
| --- | --- |
| **URL** | `/platform/identity` |
| **Role** | platform_admin / system_admin / auditor |
| **Purpose** | Governance of identities |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Use register/requests/reviews/matrix as entitled |
| **Success** | Identity workflows |
| **Denied / empty** | Role narrowing in middleware |
| **Dependencies** | IADM-03 :8101 |
| **Limitations** | Legacy catalogue caveats |
| **Evidence** | REPORTED |



### Billing

| | |
| --- | --- |
| **URL** | `/platform/billing` |
| **Role** | platform_admin (+ operational R02) |
| **Purpose** | Plans/subscriptions |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Open billing desk |
| **Success** | Billing UI |
| **Denied / empty** | Denied if not entitled |
| **Dependencies** | IADM-04 :8102 |
| **Limitations** | — |
| **Evidence** | REPORTED |



### Security / governance / analytics / ops

| | |
| --- | --- |
| **URL** | `/platform/security etc.` |
| **Role** | Per nav for R01/R02/R28 |
| **Purpose** | IADM-05…08 desks |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Follow platform nav |
| **Success** | Desk loads |
| **Denied / empty** | Auditor read-focused paths |
| **Dependencies** | IADM-05…08 :8103–8106 |
| **Limitations** | — |
| **Evidence** | REPORTED |



## D. Institution administration

### Institution home & colleges

| | |
| --- | --- |
| **URL** | `/institution` |
| **Role** | institution_admin (R03) |
| **Purpose** | Institute scope home; colleges CRUD paths |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Home → Colleges → open/new |
| **Success** | College records |
| **Denied / empty** | College admins not institution-wide |
| **Dependencies** | IADM-01 + institution routes |
| **Limitations** | — |
| **Evidence** | REPORTED |



## E. College administration (CADM)

### College profile

| | |
| --- | --- |
| **URL** | `/college/profile` |
| **Role** | college_admin / principal |
| **Purpose** | CADM-01 profile & effective config |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Open profile; edit if entitled; save |
| **Success** | Profile saved / validation errors |
| **Denied / empty** | Outside allowlist/role |
| **Dependencies** | CADM-01 :8107 |
| **Limitations** | See CADM-01 stitch/demos |
| **Evidence** | REPORTED Demo-verified |



### User administration

| | |
| --- | --- |
| **URL** | `/college/users` |
| **Role** | college_admin / principal / registrar (view rules) |
| **Purpose** | CADM-02 users |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | List → invite/detail/action/history |
| **Success** | User lifecycle actions |
| **Denied / empty** | SoD / permission denials |
| **Dependencies** | CADM-02 :8108 |
| **Limitations** | Some stories Partial on HOD seed |
| **Evidence** | REPORTED |



### Access / roles

| | |
| --- | --- |
| **URL** | `/college/access` |
| **Role** | college_admin (+ scoped) |
| **Purpose** | CADM-03 catalogue, assignments, approvals |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Navigate access sub-routes |
| **Success** | Access desks |
| **Denied / empty** | Denied roles |
| **Dependencies** | CADM-03 :8109 |
| **Limitations** | Carry-over Release 2 |
| **Evidence** | REPORTED |



### Directory

| | |
| --- | --- |
| **URL** | `/college/directory` |
| **Role** | Allowlist CADM04 |
| **Purpose** | CADM-04 student/faculty directory |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Search students; faculty limited |
| **Success** | Student rows; faculty may fail-closed |
| **Denied / empty** | Empty allowlist deny |
| **Dependencies** | CADM-04 :8110; HRM absent |
| **Limitations** | Faculty HELD without HRM-01 |
| **Evidence** | REPORTED Built DEV |



### Campus resources

| | |
| --- | --- |
| **URL** | `/college/resources` |
| **Role** | Allowlist CADM05 typically R04,R05,R08,R31 in stack |
| **Purpose** | CADM-05 campuses read-only V1 |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Search → open campus detail; avoid assuming rooms |
| **Success** | Campus list/detail |
| **Denied / empty** | Denied roles; rooms HELD messaging |
| **Dependencies** | CADM-05 :8111; IADM-01 campuses |
| **Limitations** | Rooms/decommissioned HELD |
| **Evidence** | REPORTED headed 14/14 |



### College reports

| | |
| --- | --- |
| **URL** | `/college/reports` |
| **Role** | Allowlist CADM06 |
| **Purpose** | CADM-06 reporting framework |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Open desk; expect empty real catalogue; optional synthetic in DEV |
| **Success** | Empty message / synthetic run / export denial |
| **Denied / empty** | Empty allowlist |
| **Dependencies** | CADM-06 :8112 |
| **Limitations** | CR-01..03 HELD; export blocked IADM-05 |
| **Evidence** | REPORTED |



### Integrations

| | |
| --- | --- |
| **URL** | `/college/integrations` |
| **Role** | Non-prod allowlist R04,R05 |
| **Purpose** | CADM-08 data sync |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | R05: course catalogue import validate/commit; R04: overview/history, manage denial for import |
| **Success** | Import completes DRAFT; history metadata if enabled |
| **Denied / empty** | R31/R08 denied on allowlist |
| **Dependencies** | CADM-08 :8114; ACD-01 :8083; Gateway |
| **Limitations** | Secrets facility BLOCKED; export disabled |
| **Evidence** | REPORTED |



### Audit & Compliance — UNAVAILABLE

`/college/audit-compliance` appears in nav for several roles but **page and service are missing**. Expect **404** or dead link. Use `/platform/audit` / IADM-08 for platform audit. See CADM-07 reconciliation in module register.

## F. Academics (ACD)

### Courses / subjects / curricula / batches

| | |
| --- | --- |
| **URL** | `/college/courses (and siblings)` |
| **Role** | college_admin / academic roles per middleware |
| **Purpose** | ACD-01…04 structure |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Open desk; create/edit per entitlements; R04 write cutover may be HELD |
| **Success** | Academic entities persist via Gateway |
| **Denied / empty** | 403 outside scope |
| **Dependencies** | :8083–8086 |
| **Limitations** | G-R04-01 cutover HELD |
| **Evidence** | REPORTED wave demos |



### Timetable & attendance

| | |
| --- | --- |
| **URL** | `/college/timetable , /college/attendance` |
| **Role** | R04/R05/R07/R08/R09 per rules |
| **Purpose** | ACD-05/06 |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Manage timetable; mark/review attendance |
| **Success** | Grid/sessions update |
| **Denied / empty** | HOD dept denials |
| **Dependencies** | :8087/:8088 |
| **Limitations** | Some residual FE SQL on reports |
| **Evidence** | REPORTED |



### Calendar / learning resources / assessments / analytics

| | |
| --- | --- |
| **URL** | `/college/academic-calendar , /learning-resources , /assessments , /academic-analytics` |
| **Role** | Academic roles |
| **Purpose** | ACD-07…10 |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Open respective desks |
| **Success** | Desk loads |
| **Denied / empty** | Service down → BFF errors |
| **Dependencies** | :8089–8092 |
| **Limitations** | Depth per story CSV |
| **Evidence** | REPORTED Built DEV |



## G. Student lifecycle (STM)

### Admissions / enrollment / lifecycle / documents / guardians

| | |
| --- | --- |
| **URL** | `/college/admissions etc.` |
| **Role** | college_admin / registrar / principal as entitled |
| **Purpose** | STM-02…06 admin desks |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Ensure services started (:8094/:8095/:8097 manual) |
| **Success** | Workflow progresses |
| **Denied / empty** | 502 if service not started |
| **Dependencies** | STM services |
| **Limitations** | start_stack gaps |
| **Evidence** | REPORTED |



### Student portal

| | |
| --- | --- |
| **URL** | `/student/*` |
| **Role** | student |
| **Purpose** | Self-service |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Attendance, timetable, admissions, enrollment, lifecycle, guardians, documents, address, corrections |
| **Success** | Own data visible |
| **Denied / empty** | Other roles denied |
| **Dependencies** | STM-01 host :8093 + others |
| **Limitations** | Some `@/lib/db` residuals |
| **Evidence** | REPORTED |



## H. Faculty

### Faculty today & attendance

| | |
| --- | --- |
| **URL** | `/faculty , /faculty/attendance` |
| **Role** | faculty |
| **Purpose** | Sessions and marking |
| **Prerequisites** | DEV stack + Gateway :8080 + owning service; persona from vault; allowlist if CADM desk |
| **Steps** | Take attendance for assigned sessions |
| **Success** | Marks saved |
| **Denied / empty** | Outside assignment 403 |
| **Dependencies** | ACD-06 |
| **Limitations** | — |
| **Evidence** | REPORTED / MVP path |



## Z. Unavailable / Not yet implemented

| Domain | Operator message |
| --- | --- |
| CADM-07 Audit & Compliance college desk | **Not implemented** on tip — do not use nav entry |
| FIN Finance & Accounts | Schema only — **unavailable** |
| EXM Examination | Empty stub — **unavailable** |
| HRM Employee master | Blocked/do-not-build default — faculty directory limited |
| CAM Communications | **unavailable** |
| Mobile apps | **unavailable** |
| Production cutover | **Halted** until authorized |

## Troubleshooting

| Symptom | Action |
| --- | --- |
| 404 audit-compliance | Expected — CADM-07 missing |
| Desk deny | Check allowlist env |
| Admissions 502 | Start STM-02 manually |
| Landing missing on JAVA | Use LPR tip for public `/` |
