# CampXSync Frontend UI Inventory

**Branch:** `design/ui-redesign-pass` (from `feature/java-backend-integration` at `d642d9c` — close-out report for tenant and CADM security pass)  
**Generated:** 2026-11-28 (Step 0 preflight)  
**Scope:** Visual redesign only — behaviour, APIs, role routing unchanged.

## Role code map (UI shells)

| UI role key (`UserRole`) | Typical IAM / story code | Who |
|---|---|---|
| `platform_admin` | Platform Operator (R01) | Platform desks under `/platform/*` |
| `system_admin` | System Admin (R02) | Narrower platform identity / ops desks |
| `auditor` | Auditor (R28) | Evidence / versions / audit desks |
| `institution_admin` | Institution Admin (R03) | `/institution/*` |
| `college_admin` | College Admin (R04) / College Admin (R31) in some STM docs | `/college/*` |
| `registrar` | Registrar (R31) | Subset of college operational desks |
| `faculty` | Faculty Advisor (R32 / R10) | `/faculty/*` |
| `student` | Student (R25) | `/student/*` |

Guardian linked-views exist at `/guardian/linked-views` but are **not** in `navConfigs` today.

---

## 1. Public site & access

| Route | Role(s) | Component file(s) | Headed film / test |
|---|---|---|---|
| `/` | Public | `app/page.tsx` → `components/landing/campx-story-landing.tsx` | Landing redesign branch evidence; trial screenshots under `docs/trial/screenshots/login_redesign/` (home not primary) |
| `/login` | Public | `app/(auth)/login/page.tsx` | `docs/trial/screenshots/login_redesign/`; many demos start via test-session not this form |
| `/reset-password` | Public (recovery) | `app/(auth)/reset-password/page.tsx` | Partial / auth flows |
| `/access-denied` | Any authenticated denied | `app/access-denied/page.tsx` | IADM demos for denied personas |

---

## 2. Student portal (R25)

| Route | Role(s) | Component | Coverage |
|---|---|---|---|
| `/student` | Student (R25) | `student/page.tsx` | STM demos; Stitch specs in `docs/student-dashboard/evidence/` |
| `/student/timetable` | Student (R25) | `student/timetable/page.tsx` | STM timetable stories |
| `/student/admissions` | Student (R25) | `student/admissions/page.tsx` | STM admissions |
| `/student/enrollment` | Student (R25) | `student/enrollment/page.tsx` | STM-03 demos |
| `/student/lifecycle` | Student (R25) | `student/lifecycle/page.tsx` | STM-04 demos |
| `/student/guardians` | Student (R25) | `student/guardians/page.tsx` | STM-05 demos |
| `/student/documents` | Student (R25) | `student/documents/page.tsx` | STM-06 demos (`STM-06-*`) |
| `/student/address` | Student (R25) | `student/address/page.tsx` | Student-dashboard Stitch piece 3 |
| `/student/corrections` | Student (R25) | `student/corrections/page.tsx` | Student-dashboard Stitch piece 2 |

Shell: `components/shell/sidebar.tsx`, `topbar.tsx` via dashboard layout.

---

## 3. Faculty portal (R32 / R10)

| Route | Role(s) | Component | Coverage |
|---|---|---|---|
| `/faculty` | Faculty | `faculty/page.tsx` | Trial screenshot `04`/`05` style; STM advisee demos |
| `/faculty/attendance` | Faculty | `faculty/attendance/page.tsx` | Attendance stories |
| `/faculty/sessions` | Faculty | `faculty/sessions/page.tsx` | — |
| `/faculty/timetable` | Faculty | `faculty/timetable/page.tsx` | — |
| `/faculty/advisees` | Faculty | `faculty/advisees/page.tsx` | Headed STM / login quick link |
| `/faculty/roster` | Faculty | `faculty/roster/page.tsx` | — |

---

## 4. College Admin desks (CADM / R04 / Registrar R31)

| Route | Role(s) | Component | Coverage |
|---|---|---|---|
| `/college` | College Admin (R04) | `college/page.tsx` | Trial screenshots |
| `/college/security` | College Admin (R04) | `college/security/page.tsx` | IADM-07 headed (`R04_college.png`) — summary only, no finding detail |
| `/college/governance` | College Admin (R04) | `college/governance/page.tsx` | IADM-05 college view |
| `/college/admissions` (+ intakes, offers, approvals, applications/[id]) | College Admin (R04) | `college/admissions/**` | STM admissions demos |
| `/college/enrollment` | College Admin / Registrar | `college/enrollment/page.tsx` | STM-03 |
| `/college/lifecycle` | College Admin / Registrar | `college/lifecycle/page.tsx` | STM-04 |
| `/college/account-provisioning` | College Admin / Registrar / Platform | `college/account-provisioning/page.tsx` | STM account link |
| `/college/documents` | College Admin / Registrar | `college/documents/page.tsx` | STM-06 |
| `/college/guardians` | College Admin / Registrar | `college/guardians/page.tsx` | STM-05 |
| `/college/departments` | College Admin | `college/departments/page.tsx` | — |
| `/college/faculty` | College Admin | `college/faculty/page.tsx` | — |
| `/college/students` | College Admin | `college/students/page.tsx` | — |
| `/college/timetable` | College Admin | `college/timetable/page.tsx` | — |
| `/college/batches` | College Admin | `college/batches/page.tsx` | — |
| `/college/attendance` | College Admin | `college/attendance/page.tsx` | — |
| `/college/audit` | College Admin | `college/audit/page.tsx` | — |

---

## 5. Institution Admin (R03) — IADM institute desks

| Route | IADM service | Role(s) | Component | Coverage |
|---|---|---|---|---|
| `/institution` | IADM-01 home | Institution Admin (R03) | `institution/page.tsx` | IADM-01 headed |
| `/institution/profile` | IADM-01 | R03 | `institution/profile/page.tsx` | IADM-01 / IADM-04 S5 limited nav |
| `/institution/colleges` (+ new, [id]) | IADM-01 | R03 | `institution/colleges/**` | IADM-01 |
| `/institution/lifecycle` | IADM-01 | R03 | `institution/lifecycle/page.tsx` | IADM-01 |
| `/institution/access` (+ requests, reviews, delegations, profiles/[id]) | IADM-03 | R03 | `institution/access/**` | IADM-03 headed |
| `/institution/billing` | IADM-04 | R03 | `institution/billing/page.tsx` | IADM-04 S5 headed |
| `/institution/governance` | IADM-05 | R03 | `institution/governance/page.tsx` | IADM-05 |
| `/institution/analytics` | IADM-06 | R03 | `institution/analytics/page.tsx` | IADM-06 (`iadm06-institution-desk`) |
| `/institution/security` | IADM-07 | R03 | `institution/security/page.tsx` | IADM-07 |
| `/institution/operations` | IADM-08 | R03 | `institution/operations/page.tsx` | IADM-08 |

---

## 6. Platform Operator / System Admin / Auditor — IADM desks

### IADM-01 Institute & Tenant Lifecycle
| Route | Role(s) | Component | Coverage |
|---|---|---|---|
| `/platform` | Platform Operator (R01) | `platform/page.tsx` | — |
| `/platform/institutes` | R01 | `platform/institutes/page.tsx` | IADM-01 |
| `/platform/institutes/new` | R01 | `platform/institutes/new/page.tsx` | Onboarding wizard (trial candidate) |
| `/platform/institutes/[id]` | R01 | `platform/institutes/[id]/page.tsx` | IADM-01 |
| `/platform/lifecycle` | R01 | `platform/lifecycle/page.tsx` | IADM-01 |

### IADM-02 Platform Configuration & Policy
| Route | Role(s) | Component | Coverage |
|---|---|---|---|
| `/platform/configuration` | R01, Auditor (R28) | `platform/configuration/page.tsx` | `iadm02_*_headed.mjs` |
| `/platform/configuration/[key]` | R01 | `configuration/[key]/page.tsx` | IADM-02 |
| `/platform/configuration/drafts` | R01 | `drafts/page.tsx` | IADM-02 |
| `/platform/configuration/policies` | R01 | `policies/page.tsx` | IADM-02 |
| `/platform/configuration/versions` | R01, R28 | `versions/page.tsx` | IADM-02 |
| `/platform/configuration/diagnostics` | R01 | `diagnostics/page.tsx` | IADM-02 |

### IADM-03 Identity & Access Governance
| Route | Role(s) | Component | Coverage |
|---|---|---|---|
| `/platform/identity` (+ register, matrix, handover, reviews, delegations, registrations, grant-queue, requests, profiles, catalog-changes, governance, technical, evidence) | R01, R02, R28 (evidence) | `platform/identity/**` | `iadm03_*_headed.mjs`, evidence under `docs/iadm/iadm-03/evidence/` |

### IADM-04 Subscription, Billing & Entitlements
| Route | Role(s) | Component | Coverage |
|---|---|---|---|
| `/platform/billing` | R01, R02 | `platform/billing/page.tsx` | `iadm04_*_headed.mjs` |
| `/platform/billing/audit` | R28 | `platform/billing/audit/page.tsx` | IADM-04 |

### IADM-05 Data Governance & Privacy
| Route | Role(s) | Component | Coverage |
|---|---|---|---|
| `/platform/governance` | R01 | `platform/governance/page.tsx` | `iadm05_headed.mjs` |
| `/platform/governance/audit` | R28 | `platform/governance/audit/page.tsx` | IADM-05 |

### IADM-06 Platform Analytics & Usage Insights
| Route | Role(s) | Component | Coverage |
|---|---|---|---|
| `/platform/analytics` | R01, R02 | `platform/analytics/page.tsx` | `iadm06_headed.mjs` — **trial desk** |
| `/platform/analytics/audit` | R28 | `platform/analytics/audit/page.tsx` | IADM-06 auditor export denial |

### IADM-07 Security & Compliance Governance
| Route | Role(s) | Component | Coverage |
|---|---|---|---|
| `/platform/security` | R01, R02 | `platform/security/page.tsx` | `iadm07_headed.mjs` |
| `/platform/security/audit` | R28 | `platform/security/audit/page.tsx` | IADM-07 |

### IADM-08 Audit, Health & Operations Oversight
| Route | Role(s) | Component | Coverage |
|---|---|---|---|
| `/platform/operations` | R01, R02, R28 | `platform/operations/page.tsx` | `iadm08_headed.mjs` |
| `/platform/audit` | R01 | `platform/audit/page.tsx` | Platform audit (may overlap STM/legacy) |

---

## 7. Other / linked modules

| Route | Role(s) | Notes |
|---|---|---|
| `/guardian/linked-views` | Guardian personas (story-driven) | Screen exists; not in `navConfigs` — redesign must not invent nav unless stories require it |

---

## 8. Shared shell & UI primitives

| Piece | Files |
|---|---|
| Sidebar / topbar / breadcrumbs | `components/shell/*` |
| Buttons, cards, inputs, badges, empty/error | `components/ui/*` |
| Landing | `components/landing/campx-story-landing.tsx` |
| Nav source of truth | `lib/nav-config.ts` |
| Role resolution | `lib/auth/resolve-role.ts` |
| Route guards | `middleware.ts` |

---

## 9. Evidence folders (current look)

| Area | Path |
|---|---|
| STM headed demos | `docs/demos/<STORY-ID>/screenshots/` |
| Student Stitch specs | `docs/student-dashboard/evidence/design-specs/` |
| Login / portal trial shots | `docs/trial/screenshots/login_redesign/` |
| IADM-01…08 | `docs/iadm/iadm-0N/evidence/` |
| Redesign before/after (to be filled) | `docs/design/evidence/<area>/` |

---

## 10. Inventory counts

- **App Router pages:** 92 `page.tsx` files under `frontend/src/app`
- **Headed STM demo folders:** 60+ under `docs/demos/`
- **IADM headed scripts:** `scripts/demo/iadm02_*` … `iadm08_headed.mjs` plus IADM-03/04 variants

Areas with screens **not built yet** (no `page.tsx` for future modules): mark briefs as **not built yet, design deferred** in Phase 2.
