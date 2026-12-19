# CampXSync HRM-08 HR Analytics & Reports — Stitch Design Reference

**Generated:** 2026-12-19  
**Module:** `HRM-08` — HR Analytics & Reports Service (`:8122`, `/api/v1/hrm/08/*`)  
**Stitch Project ID:** `1146753012265723044` (`projects/1146753012265723044`)  
**Stitch Project Title:** `CampXSync HRM-08 HR Analytics & Reports`  
**Stitch Design System ID:** `assets/de674de640a243c28ca63f3714c15dfa` (`CampXSync`)  
**Shell Alignment:** Inherits `frontend/src/app/(dashboard)/layout.tsx` (`DashboardClientLayout` persistent left navigation sidebar, white top utility bar with institute name, role badge, avatar, and dynamic breadcrumb trail), matching `HRM-05` Payroll Fixation and `HRM-07` Exit Management.

---

## 1. Stitch Screen Registry (`4` Locked Routes — `DESKTOP`)

| # | User Story | Locked Route | Stitch Screen ID | Stitch Title |
|---|---|---|---|---|
| 1 | `US-032` | `/my/analytics` | `79273d43a6fd4557a25615768de13866` | `CampXSync HRM-08 My Analytics` |
| 2 | `US-033` | `/college/hr-analytics/overview` | `decd98efffde4d6a807ab45332891271` | `CampXSync HRM-08 HR Analytics Overview` |
| 3 | `US-034` | `/college/hr-analytics/reports` | `74958f61d9ac4aae80022bfc28f66ed5` | `CampXSync HRM-08 Reports, Statutory Packs & Export Queue` |
| 4 | `US-035` | `/college/hr-analytics/admin` | `85921fa4e3034f1191298c5d10b00ede` | `CampXSync HRM-08 Analytics Governance & Admin` |

---

## 2. Locked CampXSync Visual Token Mapping

| Token Category | Stitch / CampXSync Value | Tailwind Utility Mapping |
|---|---|---|
| **Canvas Background** | `#F8FAFC` (`Slate-50`) | `bg-slate-50` |
| **Elevated Card Surface** | `#FFFFFF`, `1px solid #E2E8F0`, subtle ambient shadow | `rounded-xl border border-slate-200 bg-white p-6 shadow-sm` |
| **Module Eyebrow** | Uppercase `Indigo-600` (`#4F46E5`), tracking-wider | `text-xs font-semibold uppercase tracking-wider text-indigo-600` |
| **Page Title** | Bold `Slate-900` (`#0F172A`) | `text-2xl font-bold text-slate-900` |
| **Primary Action / Active Pill Tab** | `Indigo-600` (`#4F46E5`) fill, white text | `bg-indigo-600 text-white hover:bg-indigo-700` |
| **Secondary Action / Inactive Tab** | White surface, `Slate-200` border, `Slate-700` text | `border border-slate-200 bg-white text-slate-700 hover:bg-slate-50` |
| **KPI Numerals** | Tabular numerals, bold `Slate-900` | `tabular-nums text-2xl font-bold text-slate-900` |
| **Fresh / Approved Status Pill** | `Emerald-50` fill, `Emerald-700` text, `Emerald-200` ring | `bg-emerald-50 text-emerald-700 ring-1 ring-emerald-200` |
| **Stale / Pending Dual-Approval Pill** | `Amber-50` fill, `Amber-800` text, `Amber-200` ring | `bg-amber-50 text-amber-800 ring-1 ring-amber-200` |
| **k-Suppressed / Denied / Expired Pill** | `Rose-50` fill, `Rose-700` text, `Rose-200` ring | `bg-rose-50 text-rose-700 ring-1 ring-rose-200` |
| **Degraded / Unavailable Source Pill** | `Slate-100` fill, `Slate-700` text, `Slate-300` ring | `bg-slate-100 text-slate-700 ring-1 ring-slate-300` |
| **Data Table Header & Bars** | `Slate-100` header, `Indigo-600` 6px horizontal bar on `Slate-100` track | `bg-slate-50 text-slate-600`, `h-1.5 rounded-full bg-indigo-600` |

---

## 3. UI Independence & BFF Contract Compliance
- All 4 pages reside inside `frontend/src/app/(dashboard)/` so they inherit `DashboardLayout` automatically.
- **Zero `@/lib/db` imports** and **zero direct backend calls**; every fetch routes strictly through hardened BFF proxies (`/api/my/analytics/*` and `/api/college/hr-analytics/*`).
- Zero frontend KPI formula duplication; all suppression, freshness, staleness, and tier rules are rendered verbatim from HRM-08 backend payloads.
