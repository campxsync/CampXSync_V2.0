# Owner Decisions Needed (Wave 3 — document only)

**Branch:** `feature/java-backend-integration`  
**Date:** 2026-12-05  
**Rule:** Do not build these stories in this pass. Each group names the decision, a recommended default, which stories unblock, and the risk.

---

## Owner decision 2026-12-05: recommended defaults approved for all sections

| Section | Plain-language meaning now |
|---|---|
| **1. HOD department-scope** | Already resolved earlier today for CADM-02/04 Demo-verified path (ACD-01 pull). Optional Gateway push header remains optional later. |
| **2. HRM-01 / source intakes** | **Do not build.** Keep faculty directory fail-closed; no CADM-04 writes to `hrm.*`; corrections stay guided links. |
| **3. Campus rooms ownership / availability** | **Do not build.** Facilities owns rooms later; CADM-05 stays read-only; rooms/availability remain HELD/Partial with honest “unknown”. |
| **4. Reporting definitions / export policy** | **Do not build.** Keep real catalogue empty; synthetic fixture DEV-only; export denied until IADM-05 policy exists. |
| **5. College delegation addendum (IADM-02 US-033…048)** | **Close-out approved on evidence already on the branch.** Do not rebuild. US-038 stays deferred. |
| **6. Cross-service consumers / enforcers** | **Do not build.** Keep create/store/UI; fail closed when consumers absent. |
| **7. STM-07…10 readiness / live antivirus** | **Do not build.** Keep controlled/non-live malware adapter; no new AV infrastructure. |

---

## 1. Head of Department (R08) department-scope contract

**Status (2026-12-05):** **Resolved for CADM-02 / CADM-04 Demo-verified path.** Course Management (ACD-01, :8083) owns `GET /api/v1/courses/hod-department-scope`. Gateway still forwards **no** department header — consumers pull with the caller's verified identity and fail closed. Owner approved DEV-only synthetic seed for existing `hod.campx@gmail.com` (see `HOD_R08_SEED_LEDGER.json`). CADM-02 US-009/015/018/019/031/035/037 and CADM-04 US-013/040 are Demo-verified (`docs/cadm/evidence/hod_department_scope/`).

**Still open (optional later):** Whether Gateway should later *push* a trusted department header (not required by current contract). CADM-06 R08 **report-run** positive path stays carry-over until owner publishes CR-01/02/03 definitions.

**Original decision text (kept for history):** Who publishes the authoritative department list for a Head of Department (R08), and how does the API Gateway pass it? Recommended default was ACD-01 ownership + seed; Gateway header was aspirational — implemented path is **pull**, not push.

---

## 2. Human Resource Management (HRM-01) and source-side contracts

**Owner decision 2026-12-05:** recommended default accepted — **do not build**.

**Decision needed (historical):** Approve building HRM-01 (Employee Information / faculty-service), and/or publish admin correction-intake contracts from Student Management and HRM. Also decide whether any Directory attribute is CADM-04-owned (CO-01).

**Recommended default:** Keep faculty directory fail-closed until HRM-01 exists. Do not let CADM-04 write `hrm.*` or invent owned fields. Correction referrals stay guided links until source intakes exist.

**Unblocks (when later approved):** CADM-04-US-011, US-018, US-036, US-043, US-015, US-032, US-028 (allowlist widen is a setting change only).

**Risk if skipped:** Faculty search/detail/duplicates remain HELD; Directory cannot honestly show faculty rows.

---

## 3. Campus rooms ownership, decommissioned status, operational availability

**Owner decision 2026-12-05:** recommended default accepted — **do not build**.

**Decision needed (historical):** Designate the room-owning service (Facilities or interim owner), add an explicit operational availability field (OPEN / CLOSED / OUT_OF_SERVICE), and add DECOMMISSIONED (or equivalent) to campus/room status.

**Recommended default:** Facilities owns rooms; Campus Resources (CADM-05) stays read-only. Until then, show campuses Demo-verified and rooms/availability as HELD/Partial with honest “unknown”.

**Unblocks (when later approved):** CADM-05-US-011, US-013, US-014, US-016, US-018, US-020.

**Risk if skipped:** Room desks and decommissioned views stay HELD; availability remains “unknown”.

---

## 4. Reporting held stories (first report approval, bounded reads, export policy)

**Owner decision 2026-12-05:** recommended default accepted — **do not build**.

**Decision needed (historical):** (a) Approve the first real report definition(s) for College User Account Register (CR-01), Directory Summary (CR-02), optional Activity Summary (CR-03). (b) Require source owners to publish bounded/aggregate read contracts. (c) Approve IADM-05 export policy (format, delivery, size).

**Recommended default:** Keep real catalogue empty; keep synthetic fixture DEV-only; keep export denied until IADM-05 policy exists.

**Unblocks (when later approved):** CADM-06-US-036, US-037, US-038, US-039.

**Risk if skipped:** No production report runs; export remains correctly denied.

---

## 5. College delegation extension (IADM-02 addendum US-033…048)

**Owner decision 2026-12-05:** recommended default accepted — **close-out on existing DEV evidence; do not rebuild.** US-038 stays deferred.

### Reconciliation (pending CSV vs build report)

| Claim | Finding after repository inspection |
|---|---|
| Pending CSV: “build only after `DELEGABLE_CATALOGUE_DECISION.md` is OWNER-APPROVED” | **`docs/iadm/iadm-02/DELEGABLE_CATALOGUE_DECISION.md` is already `OWNER-APPROVED 30th Nov 2026`** (website / email / phone profile fields). |
| Earlier build report: “already built in DEV and awaiting approval” | **True for the DEV code path** — college delegation services, consumer lookup, headed delegation scripts, and CADM-01 adapters exist. |
| Close-out evidence | CADM-01 uses live `HttpIadm02DelegationLookup` (factory wires HTTP; stub only when forced). Headed renew film: `docs/iadm/iadm-02/evidence/delegation/05a_r01_renew.png` (US-042). Headed pack: `evidence/delegation/DEMO.md` **8/8** (US-047). |

**Decision needed (historical):** Issue the approval phrase for the addendum close-out (and confirm CADM-01 uses live lookup, not stub). Do **not** authorize a second build of the same extension.

**Recommended default:** Accept DEV build as-is; close US-033…048 with evidence already on branch after owner phrase; keep US-038 deferred (no setting apply in first catalogue).

**Unblocks:** IADM-02-US-033…037, US-042…048 close-out / Demo steps as applicable (US-038 remains deferred).

**Risk if skipped or if rebuilt:** Duplicate work and status inflation.

---

## 6. Cross-service wiring (delegation consumers, domain governance, live security enforcers, view-only policy)

**Owner decision 2026-12-05:** recommended default accepted — **do not build**.

**Decision needed (historical):**

- Which services consume IADM-03 delegations (US-009/010)?
- Which domain services publish real IADM-05 retention/export/erasure execution contracts (US-017/028)?
- Whether view-only IADM-06 policy checks need a separate IADM-05 outcome endpoint (US-021)?
- Which security-enforcing services publish live enforcement status to IADM-07 (US-009)?

**Recommended default:** Keep create/store/UI working; fail closed when consumers/enforcers absent; record view-only outcomes via shared audit until a dedicated outcome API is approved.

**Unblocks (when later approved):** IADM-03-US-009, US-010; IADM-05-US-017, US-028; IADM-06-US-021; IADM-07-US-009.

**Risk if skipped:** Governance and security desks show simulated or partial enforcement forever.

---

## 7. Student Module operational readiness and live antivirus

**Owner decision 2026-12-05:** recommended default accepted — **do not build** (no live AV infrastructure).

**Decision needed (historical):** Authorize STM-07…STM-10 operational readiness sign-off scope, and authorize wiring a live antivirus endpoint for document uploads (today `ControlledMalwareScanAdapter` has `liveEndpoint=false`).

**Recommended default:** Keep STM-03…06 readiness as complete for that slice; keep malware scanning in controlled/non-live mode until AV infrastructure is approved (new infrastructure is out of scope for this pass).

**Unblocks (when later approved):** STM-03-EN-007; STM-06-EN-003; STM-CROSS-EN-014.

**Risk if skipped:** Cross-module DoD and live AV remain Partial with an honest deferral note.
