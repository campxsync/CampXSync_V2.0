# CADM-07 — User Story Reconciliation (US-028, US-031…US-037)

**Date:** 2026-12-07  
**Sources compared:** `docs/user-stories/CADM-07_User_Stories.csv`, `STEP0_REPORT.md`, `BUILD_REPORT.md`, `OWNER_DECISION_REGISTER.md`  
**Missing sources:** CADM-07 Blueprint V1.1 — **NOT FOUND**; CADM-07 Change-log & Carry-Over — **NOT FOUND**  
**Mode:** Documentation only — not implementation authorisation

Legend for **Required change:** UPDATE AC = acceptance criteria text must change; ADD AC = new criterion; IAM GAP = permission not in activated `cadm07.*` set; CONTRACT = external service contract; OPEN = owner clarification still required.

---

## US-028 — Compliance Activity History

| Existing acceptance criterion (CSV) | Approved owner decision | Required change | Evidence / dependency |
|---|---|---|---|
| HELD until CO-22 and CO-33 owner-approved | Business disposition for metadata/visibility/retention **owner** recorded | UPDATE AC — replace “HELD until” gate with “owner business decisions recorded; remaining: duration + enforcing service + metadata contract” | `OWNER_DECISION_REGISTER.md`; CO human text still unverified (changelog NOT FOUND) |
| Source/metadata contract and retention owner verified | Metadata fields + Shared Audit reference model approved; Institute Admin defines retention; platform enforces; **duration undecided** | ADD AC — fail closed if retention policy not configured; do not invent duration | Retention duration OPEN; enforcer service unnamed |
| Metadata only (actor, control/event refs, timestamps, outcomes); no evidence bytes / full payloads | Aligns; adds module/record ref; forbids duplicating authoritative audit rows | UPDATE AC — expand allowed metadata list; forbid payload/evidence duplication | Shared Audit remains source of truth |
| R04 college-wide; **R05 Principal, R08, R31 own-only** | R04 + **R31 college-wide**; **R10 — Faculty** and **R08 — HOD** own-only; **R05 — Principal** not granted in corrected table | **UPDATE AC** — R31 → college-wide; own-only moves to R10+R08 (not R05) | Keys `history.view-all` / `history.view-own`; R10 history is **IAM GAP** (R10 denied CADM-07 desk in US-012) |
| No cross-college history | Affirmed | Keep | CollegeScopeGuard pattern |
| Principal (R05) own-only (CSV) | Corrected: Faculty (R10) own-only; Principal not listed | **UPDATE AC** | RBAC Matrix V3.0 naming correction 2026-12-07 |

**Permissions:** Map college-wide → `cadm07.history.view-all` (R04 — College Administrator, R31 — Registrar); own-only → `cadm07.history.view-own` (R10 — Faculty, R08 — HOD). R10 grant is an **IAM GAP** relative to constrained V1 desk denial.

**Tests required:** college-wide R04/R31; own-only R10/R08; R05 Principal deny-or-absent per corrected table; cross-college deny; no payload/evidence bytes in CADM-07 store; audit-event reference lookup without mutation; empty metadata vs unavailable.

**Architecture conflict:** Constrained V1 US-006 forbade durable history store — enabling US-028 requires a **new authorised metadata store** (college-scoped, RLS). Not invented here.

---

## US-031 — College Audit Event Search and Detail

| Existing AC (CSV) | Owner decision | Required change | Evidence / dependency |
|---|---|---|---|
| HELD until US-002 READY + owner approves CC-01 + published college-scope read contract | Purpose/audience/filters/details approved; **contract still required** | UPDATE AC — business gates settled; keep **technical** HELD/PARK until Shared Audit college READ published | STEP0 CC-01 = PARK |
| Wire real contract; fixture isolation; empty vs unavailable; college scope; append-only | Affirmed; filters listed; no synthetic-as-real | ADD AC — exact filter set (date, user, module, action, record, outcome) subject to contract | Contract may subset filters — do not invent fields beyond contract |
| Eligible users (implied four matrix roles from earlier stories) | **Only R04 and R31**; **R05 — Principal**, **R10 — Faculty**, **R08 — HOD** **no access** | **UPDATE AC** — deny Principal, Faculty, HOD on real search/detail | Conflicts with constrained V1 allowlist including R05/R08 for desk/search fixtures |
| No real contract assumed | Affirmed | Keep | Shared Audit college READ **NOT FOUND** (STEP0) |

**Permissions:** Real search needs `cadm07.search` (+ view) for R04/R31 only on this feature. R05 — Principal, R10 — Faculty, and R08 — HOD must be denied search API even if desk allowlisted for other panels — **IAM / server gate UPDATE**.

**Tests:** R04/R31 success; R05/R10/R08 deny; R03/R28 deny; cross-college deny; empty vs unavailable; fixture never in real results; append-only mutation deny; pagination caps.

**Readiness:** **NOT implementation-ready** — contract missing.

---

## US-032 — Published Control Checklist

| Existing AC | Owner decision | Required change | Evidence / dependency |
|---|---|---|---|
| HELD until owner approves CC-02 + IADM-07 college-applicability/read contract | Display fields + lifecycle + access approved; **contract still required** | UPDATE AC — business settled; technical HELD until IADM-07 contract | STEP0 CC-02 = PARK |
| Read-only checklist/detail; no local authoring; empty vs unavailable | Affirmed; unavailable ≠ empty; withdrawn not active | ADD AC — version/withdrawal/historical-ref behaviour as decided | Do not invent missing IADM-07 fields |
| Four eligible roles (from related stories) | **Only R04 and R31**; R05 — Principal, R10 — Faculty, R08 — HOD **no access** | **UPDATE AC** | Same allowlist conflict as US-031 |

**Permissions:** `cadm07.checklist.view` for R04/R31 only on this feature.

**Tests:** R04/R31 read; R05/R10/R08 deny; no authoring endpoints; unavailable message; withdrawn excluded from active; no invented scores/traffic lights.

**Readiness:** **NOT implementation-ready** — IADM-07 contract missing.

---

## US-033 — Evidence Submission

| Existing AC | Owner decision | Required change | Evidence / dependency |
|---|---|---|---|
| HELD until storage owner, classification, object access, upload, max size, retention/deletion, attribution, R04 write scope, shared audit attribution | Ownership split + workflow + metadata + security principles approved; **formal storage establishment still required**; sizes/formats not invented | UPDATE AC — reflect Document/Evidence Storage owns bytes; CADM-07 workflow+metadata; orphaned-file rule | STEP0 CC-03 = PARK; STM-06 is candidate only — **not** assigned by this task |
| No evidence bytes in CADM-07 | Affirmed | Keep | US-006 spirit continues for bytes |
| R04 write scope (CSV) | R04 **and R31** submit; R05 — Principal, R10 — Faculty, R08 — HOD no default | **UPDATE AC** — add R31 submit; deny R05/R10/R08 by default | IAM GAP — no activated `cadm07.evidence.*` / submit keys (US-004 activated none) |

**Workflow / states:** Submission status vocabulary not fully named beyond “submission status” — OPEN if need canonical enum.

**Tests:** authorised submit; unauthorised deny; no public URL; audit fail-closed; storage success + CADM-07 fail ⇒ not success; no bytes in CADM-07 DB.

**Readiness:** **NOT implementation-ready**.

---

## US-034 — Evidence Review and Separation of Duties

| Existing AC | Owner decision | Required change | Evidence / dependency |
|---|---|---|---|
| HELD until reviewer/approver roles and transitions owner-approved; submitter cannot approve/review own; R04 W ≠ approval | Detailed review/approve/SoD/edit-lock/rejection/record rules approved; **do not invent canonical roles** | UPDATE AC — replace HELD-until with approved rules; ADD AC for Accepted/Rejected/More info; lock-after-action; concurrency; notify on reject | Journey F; CADM-03 assignment model required |
| No review before approval (of gates) | Gates now business-approved; still blocked on IAM + US-033 | Keep dependency on US-033 + reviewer grants | IAM GAP — reviewer/approver permissions |

**Permissions:** Separate review vs approve grants; assignment-based **R10 — Faculty** (not R05).

**Tests:** SoD matrix (self-submit/review/approve); lock after review; race edit vs approve; rejected preserved; R08 default deny; unassigned R10 Faculty deny.

**Readiness:** **NOT implementation-ready**.

---

## US-035 — Remediation Tracking

| Existing AC | Owner decision | Required change | Evidence / dependency |
|---|---|---|---|
| HELD until fields, transitions, assignment, due dates, closer, SoD approved; no invented scores; no silent rewrite | Proposed workflow **accepted**; fields/SoD/audit detailed; owner text still lists formal contract alignment outstanding | UPDATE AC — encode Open→…→Closed (+ Returned/Reopened); ADD SoD closure rules; ADD control-version preservation | STEP0 CC-04 = PARK; unused `audit.compliance_*` DDL ≠ approved store |
| (states not named in CSV) | Explicit state machine | ADD AC — only approved transitions | Do not invent extra states |

**Permissions:** initiate / assign / transition / close — IAM GAP (no remediation keys activated).

**Tests:** transition legality; assignee cannot close own; creator cannot auto-close; withdrawal does not delete; overdue only with approved due date; audit each transition.

**Readiness:** **NOT implementation-ready** (formal contract alignment still called out by owner).

---

## US-036 — Investigation Notes

| Existing AC | Owner decision | Required change | Evidence / dependency |
|---|---|---|---|
| HELD until note model, visibility, retention, audit attribution approved; notes must not mutate audit events | Model, visibility, edit/immutability, no attachments, confidentiality approved | UPDATE AC — encode permissions/visibility/immutability/no-delete/no-attachments | Retention duration OPEN |
| Exclude from constrained V1 UI (notes) | Still excluded until implementation wave authorised | Keep for constrained V1 | US-038 gated screens remain until build authorised |

**Permissions:** notes create/view — IAM GAP.

**Tests:** visibility matrix; author-only edit pre-closure; immutable after closure; no audit-event mutation; no cross-college; no default export.

**Readiness:** **NOT implementation-ready**.

---

## US-037 — Evidence Download and Export

| Existing AC | Owner decision | Required change | Evidence / dependency |
|---|---|---|---|
| HELD until IADM-05 (where required), storage, classification, delivery, link expiry, max size; default no format/link; view ≠ download | Download matrix + **mandatory ZIP bulk export** + short-lived links + audit + retention ownership | **UPDATE AC** — ZIP bulk export is **in scope** (must not defer); ADD HOD department-only ZIP; ADD historical/rejected rules | Depends US-033 + storage contracts; IADM-05 applicability still where required — OPEN if export policy needs IADM-05 |
| No stored artifact / no download link (default locked) | Links are short-lived via storage — not CADM-07 durable artifacts | UPDATE AC — clarify no durable export artifact store in CADM-07; ZIP generation via authorised storage interface | IAM GAP — download/export keys |

**Tests:** view without download; explicit download grant; HOD other-dept deny; ZIP membership scope; expired link; revoked permission; unavailable storage; audit success/fail.

**Readiness:** **NOT implementation-ready**.

---

## Summary of acceptance-criteria actions

| Story | AC rewrite needed? | Primary delta |
|---|---|---|
| US-028 | Yes | R31 college-wide; metadata list; retention owner without duration |
| US-031 | Yes | R04/R31 only; filter list; contract still blocking |
| US-032 | Yes | R04/R31 only; lifecycle; contract still blocking |
| US-033 | Yes | R31 submit; storage ownership split; orphan handling |
| US-034 | Yes | Full SoD/review vocabulary; assignment-based R10 Faculty |
| US-035 | Yes | Explicit state machine + SoD closure |
| US-036 | Yes | Visibility/immutability/no attachments |
| US-037 | Yes | **Mandatory ZIP**; HOD dept scope; explicit download permission |

**CSV file:** Target level remains `HELD (by design)` / Implementation `yet to pickup` until an implementation wave is authorised. Role-name correction applied in decision docs (2026-12-07). Full AC text rewrite still recommended as a separate owner-authorised CSV edit.
