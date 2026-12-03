# CADM-03-US-009 Stitch vs Live Side-by-Side Capture (1440×900)

**Owner sign-off:** **ACCEPTED** for all 8 screens on 2026-12-03 (`Demo-verified`).
**Index HTML:** `docs/cadm/cadm-03/evidence/proof_pass/us009/SIDE_BY_SIDE.html`
**Match Report:** `docs/design/stitch/cadm-03/MATCH_REPORT.md`

| Screen | Stitch Design | Live URL | Side-by-Side PNG | Data Note |
|---|---|---|---|---|
| S01 Access Overview | `docs/design/stitch/cadm-03/s01_access_overview/code.html` | `/college/access` | `side_by_side_01_access_overview.png` | Data differs: Stitch shows sample counts (14/6/342) and mock activity rows; Live shows real DEV counts & college allowlist/permission keys. |
| S02 Role Catalogue | `docs/design/stitch/cadm-03/s02_role_catalogue/code.html` | `/college/access/catalogue` | `side_by_side_02_role_catalogue.png` | Data differs: Stitch shows 248 mock roles; Live shows the 9 governed Release 1 allowlist roles. |
| S03 Assignments List | `docs/design/stitch/cadm-03/s03_assignments/code.html` | `/college/access/assignments` | `side_by_side_03_assignments.png` | Data differs: Stitch shows mock names/emails; Live shows real DEV assignment UUIDs and statuses. |
| S04 New Request | `docs/design/stitch/cadm-03/s04_new_request/code.html` | `/college/access/request` | `side_by_side_04_new_request.png` | Data differs: Stitch shows pre-filled mock form; Live shows interactive form with optional Valid from/Valid to (US-033). |
| S05 Approval Queue (R05 Principal) | `docs/design/stitch/cadm-03/s05_approval_queue/code.html` | `/college/access/approvals` | `side_by_side_05_approval_queue.png` | Data differs: Stitch shows 3 mock pending items; Live shows real DEV AWAITING_APPROVAL queue (empty if none pending). |
| S06 Delegations | `docs/design/stitch/cadm-03/s06_delegations/code.html` | `/college/access/delegations` | `side_by_side_06_delegations.png` | Data differs: Stitch shows 3 mock delegations; Live shows real DEV cadm03.delegations rows. |
| S07 Effective Access | `docs/design/stitch/cadm-03/s07_effective_access/code.html` | `/college/access/effective?subjectUserId=619b460b-d7f9-46b6-b11a-56045a130a52` | `side_by_side_07_effective_access.png` | Data differs: Stitch shows mock Dr. Evelyn Vance grants; Live shows real DEV evaluated grants for sample subject UUID. |
| S08 Access Review | `docs/design/stitch/cadm-03/s08_access_review/code.html` | `/college/access/review` | `side_by_side_08_access_review.png` | Data differs: Stitch shows 1,428 mock grants; Live shows real DEV college assignments with Expired validity status. |

Generated: 2026-12-03T10:55:47.083Z