# CADM-03 Stitch vs Live Measurement Report (`1440×900`)

**Date:** 2026-12-03  
**Method:** Playwright `getComputedStyle` + DOM structure extraction at `1440×900` on `docs/design/stitch/cadm-03/s01..s08/code.html` and live `/college/access*` routes.  
**Status:** Reworked; `CADM-03-US-009` remains `awaiting owner sign-off`.

---

## Shared Shell (`access-shell.tsx`)

| Element | Stitch | Live | Match (Yes/No) | Fixed |
|---|---|---|---|---|
| Surface background | `#F4F7FB` | `#F4F7FB` (`bg-[#F4F7FB]`) | Yes | Yes (`access-shell.tsx`) |
| Sidebar width & header height | `256px` / `64px` | `256px` / `64px` | Yes | Already matched |
| Font family | `Inter, sans-serif` | `Outfit, Plus Jakarta Sans, sans-serif` | No | Carry-over (global app layout font) |
| Navigation layout | Left sidebar only | Left sidebar + horizontal `cadm03-access-nav` pill strip (`#E8F0FE` / `#0D3A82`) | No | Styled as understated tab strip; kept for `data-testid` contract |
| Card surface & border | Borderless white `rounded-2xl` (`0px` border, subtle shadow) | Borderless white `rounded-2xl` (`0px` border, `shadow-[0_1px_4px_rgba(0,0,0,0.02)]`) | Yes | Yes (all 8 screens) |
| Primary button | `#1F6FEB`, white text, `12px` radius (`rounded-xl`) | `rgb(31, 111, 235)`, white text, `12px` radius | Yes | Yes (all primary CTAs) |

---

## S01 Access Overview (`/college/access`)

> **Data note:** Stitch shows sample counts (`14` / `6` / `342`) and mock `Recent activity` table; Live shows real DEV counts and college allowlist/permission keys.

| Element | Stitch | Live | Match (Yes/No) | Fixed |
|---|---|---|---|---|
| Page title (`h1`) | `Access overview` (`36px`, `700`) | `Access overview` (`36px`, `700`) | Yes | Yes |
| Primary CTA | `+ New request` (`#1F6FEB`, `12px`) | `+ New request` (`rgb(31, 111, 235)`, `12px`) | Yes | Yes |
| Summary metrics strip | `border-y` 3-col strip (`text-4xl`) | `border-y` 3-col strip (`text-4xl`) | Yes | Yes |
| Right column | `College Scope Guard` + `Quick Navigation` cards | `College Scope Guard` + `Quick Navigation` cards | Yes | Yes |
| Activity section | 4-col mock `Recent activity` table | `Recent activity` live queue + allowlist/keys cards | No | Live shows real DEV queue/allowlist |

---

## S02 Role Catalogue (`/college/access/catalogue`)

> **Data note:** Stitch shows `248` mock roles; Live shows the `9` governed Release 1 allowlist roles.

| Element | Stitch | Live | Match (Yes/No) | Fixed |
|---|---|---|---|---|
| Page title (`h1`) | `Role catalogue` (`30px`, `700`) | `Role catalogue` (`36px`, `700`) | Yes (text) | Yes (`titleOverride`) |
| Read-only notice banner | Amber `rounded-2xl` banner | Amber `rounded-2xl` banner | Yes | Yes |
| KPI cards | 3 borderless cards (`rounded-2xl`, `0px` border) | 3 borderless cards (`rounded-2xl`, `0px` border) | Yes | Yes |
| Table columns | `Role code`, `Role name`, `Assignable by me`, `Approval required`, `Available in release one` | `Role code`, `Role name`, `Assignable by me`, `Approval required`, `Available in release one` | Yes | Yes |
| Header actions / pagination | `Filter Catalogue`, `Export Schema`, `Previous/Next` | Omitted (unbuilt features) | No | Carry-over (no unbuilt UI) |

---

## S03 Assignments List (`/college/access/assignments`)

> **Data note:** Stitch shows mock names/emails; Live shows real DEV assignment UUIDs and statuses.

| Element | Stitch | Live | Match (Yes/No) | Fixed |
|---|---|---|---|---|
| Page title (`h1`) | `Assignments` (`30px`, `700`) | `Assignments` (`36px`, `700`) | Yes (text) | Yes |
| Primary CTA | `+ New assignment` (`#1F6FEB`, `12px`) | `+ New assignment` (`rgb(31, 111, 235)`, `12px`) | Yes | Yes |
| Filter bar | Borderless `rounded-2xl` card | Borderless `rounded-2xl` card | Yes | Yes |
| Table columns | `Person`, `Role`, `Scope`, `Status`, `Validity`, `Actions` | `Person`, `Role`, `Scope`, `Status`, `Validity`, `Actions` | Yes | Yes |
| Status pills | Emerald `Active`, Amber `Pending`, Rose `Expired` | Emerald `ACTIVE`, Amber `Pending`, Rose `Expired` | Yes | Yes |
| Export CSV / Person names | `Export CSV` + display names | Omitted `Export CSV`; shows subject UUIDs (no PII) | No | Carry-over (privacy & unbuilt export) |

---

## S04 New Request (`/college/access/request`)

> **Data note:** Stitch shows pre-filled mock form; Live shows interactive form with optional `Valid from` / `Valid to` (US-033).

| Element | Stitch | Live | Match (Yes/No) | Fixed |
|---|---|---|---|---|
| Page title (`h1`) | `Request Access & Roles` (`30px`, `700`) | `Request Access & Roles` (`36px`, `700`) | Yes (text) | Yes |
| Layout | 2-column form card + `Validation Summary` / `Need Assistance?` | 2-column form card + `Validation Summary` / `Need Assistance?` | Yes | Yes |
| Submit button | `#1F6FEB`, white text, `12px` radius | `rgb(31, 111, 235)`, white text, `12px` radius | Yes | Yes |
| Validity window fields | Not in Stitch | Optional `Valid from` / `Valid to` date inputs | No | Required by US-033 |

---

## S05 Approval Queue (`/college/access/approvals`)

> **Data note:** Stitch shows `3` mock pending items; Live shows real DEV `AWAITING_APPROVAL` queue (empty when none pending).

| Element | Stitch | Live | Match (Yes/No) | Fixed |
|---|---|---|---|---|
| Page title (`h1`) | `Approval queue` (`30px`, `700`) | `Approval queue` (`36px`, `700`) | Yes (text) | Yes |
| KPI cards | Borderless `rounded-2xl` cards (`0px` border) | Borderless `rounded-2xl` cards (`0px` border) | Yes | Yes |
| Approve / Reject controls | Modal reject + `Batch Review` / `Toggle Empty State` | Inline rejection reason per row (US-026) | No | Kept inline per US-026 |

---

## S06 Delegations (`/college/access/delegations`)

> **Data note:** Stitch shows `3` mock delegations; Live shows real DEV `cadm03.delegations` rows.

| Element | Stitch | Live | Match (Yes/No) | Fixed |
|---|---|---|---|---|
| Page title (`h1`) | `Delegations` (`30px`, `700`) | `Delegations` (`36px`, `700`) | Yes (text) | Yes |
| KPI cards | 3 borderless cards (`rounded-2xl`, `0px` border) | 3 borderless cards (`rounded-2xl`, `0px` border) | Yes | Yes |
| Left form & button | `Issue New Delegation` + `#1F6FEB` button | `Issue New Delegation` + `#1F6FEB` button | Yes | Yes |
| Right registry | 6-col table (`Registrar`, `Assigned Roles`, `Scope`, `Validity Period`, `Status`, `Actions`) | 6-col table (`Registrar`, `Assigned Roles`, `Scope`, `Validity Period`, `Status`, `Actions`) | Yes | Yes (converted from `<ul>` to `<table>`) |
| Persona toggle buttons | `College Admin View` / `Registrar Persona` buttons | Omitted (live auth determines persona) | No | Carry-over (real RBAC) |

---

## S07 Effective Access (`/college/access/effective`)

> **Data note:** Stitch shows mock `Dr. Evelyn Vance` grants; Live shows real DEV evaluated grants for sample subject UUID.

| Element | Stitch | Live | Match (Yes/No) | Fixed |
|---|---|---|---|---|
| Page title (`h1`) | `Effective access` (`24px`, `700`) | `Effective access` (`36px`, `700`) | Yes (text) | Yes |
| Evaluation notice banner | Borderless white `rounded-2xl` notice | Borderless white `rounded-2xl` notice | Yes | Yes |
| 2-column layout | `Active assignments` table + `Pending requests` right column | `Active assignments` table + `Pending requests` right column | Yes | Yes |
| Directory Metadata / dropdown | Mock `Directory Metadata` card & name dropdown | UUID input bar (`Load effective access` `#1F6FEB`) | No | Carry-over (UUID lookup) |

---

## S08 Access Review (`/college/access/review`)

> **Data note:** Stitch shows `1,428` mock grants; Live shows real DEV college assignments with `Expired` validity status.

| Element | Stitch | Live | Match (Yes/No) | Fixed |
|---|---|---|---|---|
| Page title (`h1`) | `Access review` (`30px`, `700`) | `Access review` (`36px`, `700`) | Yes (text) | Yes |
| KPI cards | 4 borderless cards (`rounded-2xl`, `0px` border) | 4 borderless cards (`rounded-2xl`, `0px` border) | Yes | Yes |
| Table columns | `Person`, `Role`, `Department / Scope`, `Valid Until / Assigned Date`, `Status`, `Actions` | `Person`, `Role`, `Department / Scope`, `Valid Until / Assigned Date`, `Status`, `Actions` | Yes | Yes |
| Export / Batch / Pagination | `Export report`, `Batch actions`, `1 2 3 ...` | Omitted (unbuilt features) | No | Carry-over (no unbuilt UI) |
