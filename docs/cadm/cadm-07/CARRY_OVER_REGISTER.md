# CADM-07 — Updated Carry-over Register

**Date:** 2026-12-07  
**Last update:** Dependency & Contract Establishment Wave — proposals drafted; technical deps **not** closed  
**Basis:** CSV blueprint references + `BUILD_REPORT.md` §7 + owner decisions + dependency proposals under `docs/cadm/cadm-07/`  
**Missing source:** `CADM-07_v1.1_Change_log_and_Carry_Over.md` — **NOT FOUND** on disk  
**Rule:** Owner business decisions and **proposal docs** close decision/doc blockers only. Technical dependencies stay open until contracts are **published** and capabilities exist. Human-readable CO descriptions are taken from CSV/STEP0/BUILD themes where Change-log text is unavailable — **not invented as authoritative Change-log prose**.

---

## 1. Status legend

| Status | Meaning |
|---|---|
| **OWNER-DECISION RESOLVED (business)** | Owner settled the business question; technical work may remain |
| **PARTIALLY RESOLVED** | Some aspects decided; critical remainder open |
| **OPEN — TECHNICAL** | Contract/implementation dependency unresolved |
| **OPEN — DOCS** | Source document missing |
| **IMPLEMENTED (constrained V1)** | Already handled in constrained framework |

---

## 2. Carry-over items

| CO ref (CSV) | Human-readable theme (from CSV/STEP0/BUILD — Change-log text NOT FOUND) | Linked stories | Prior status | Updated status | Notes |
|---|---|---|---|---|---|
| CO-02 | College shared-audit read / CC-01 wiring | US-031 | PARK | **PARTIALLY RESOLVED** + **OPEN — TECHNICAL** | Proposal: `SHARED_AUDIT_CONTRACT_PROPOSAL.md` — **not published** |
| CO-03 | Allowlist / access control defaults | US-004, US-011 | Implemented empty default | **IMPLEMENTED (constrained V1)** | Real-feature role narrowing (R05 Principal / R10 Faculty / R08 HOD off search/checklist) is a **new** follow-on |
| CO-04 | Department scope not client-supplied | US-016, US-037 HOD | Fixture-proven | **OPEN — TECHNICAL** for real HOD download/export dept filter | Trusted department source still required for positive real path |
| CO-05…CO-09 | Evidence storage / classification / access / upload family | US-033, US-037 | PARK | **PARTIALLY RESOLVED** + **OPEN — TECHNICAL** | STM-06 assessment: `STM06_STORAGE_CAPABILITY_ASSESSMENT.md` — binding + ZIP still open |
| CO-10…CO-12 | Remediation fields / transitions / assignment family | US-035 | PARK | **PARTIALLY RESOLVED** + **OPEN — TECHNICAL** | Domain draft: `REMEDIATION_AND_INVESTIGATION_CONTRACTS.md`; schema/IAM still open |
| CO-15 | Investigation notes | US-036 | HELD | **PARTIALLY RESOLVED** + **OPEN — TECHNICAL** | Domain draft in remediation/notes contract doc; store + retention duration open |
| CO-16 / CO-28 | Gateway-level rate limiter | US-024 | Service limiter done; gateway group registered | **OPEN — TECHNICAL** | Unchanged — not closed by this decision pack |
| CO-17 | Evidence download / export policy | US-037 | HELD | **PARTIALLY RESOLVED** + **OPEN — TECHNICAL** | ZIP required; STM-06 **ZIP NOT FOUND**; binding open |
| CO-18 | UX empty/unavailable wording | US-009 | Recommended defaults shipped | **IMPLEMENTED (constrained V1)** / OWNER-OPEN wording may still refine | Unchanged by HELD decisions |
| CO-19 | No shadow audit store | US-006 | Constrained V1 none | **OWNER-DECISION RESOLVED (business)** for “no duplicate audit DB”; metadata stores for history/notes/evidence **separately gated** | Do not treat as licence to invent schema |
| CO-20 | Port/route defaults | US-003 | Verified `:8113` / `/api/v1/cadm/07` | **IMPLEMENTED (constrained V1)** | — |
| CO-21 | Park real-source without contracts | US-002, US-031, US-032 | PARK | **OPEN — TECHNICAL** | Still correct — contracts missing |
| CO-22 | History metadata / disposition | US-028 | HELD | **PARTIALLY RESOLVED** | Schema proposal `CADM07_METADATA_SCHEMA_DESIGN.md`; duration open; no DDL |
| CO-23…CO-26 | Evidence delivery / link / retention / deletion family | US-033, US-037 | PARK | **PARTIALLY RESOLVED** + **OPEN — TECHNICAL** | Short-lived links + storage enforces retention decided; limits/contracts open |
| CO-27 | Fixture isolation | US-010 | Implemented | **IMPLEMENTED (constrained V1)** | Affirmed again for US-031 (never present synthetic as real) |
| CO-29 | Separation of duties (evidence/review) | US-034 | HELD | **PARTIALLY RESOLVED** + **OPEN — TECHNICAL** | SoD rules decided; IAM reviewer/approver grants open |
| CO-30 | IADM-07 college applicability checklist | US-032 | PARK | **PARTIALLY RESOLVED** + **OPEN — TECHNICAL** | Proposal: `IADM07_CONTROL_READ_CONTRACT_PROPOSAL.md` — **not published** |
| CO-31 | Shared audit attribution / role boundaries | US-007, US-012, US-015 | Partial | **OPEN — TECHNICAL** for new action event names | R28 stays IADM-08 |
| CO-33 | Retention owner (history) | US-028 | HELD | **PARTIALLY RESOLVED** | Matrix in `RETENTION_LIFECYCLE_DESIGN.md`; **duration undecided**; enforcer unnamed |
| CO-34 | Evidence attribution / storage gates | US-033 | PARK | **PARTIALLY RESOLVED** + **OPEN — TECHNICAL** | Attribution required; storage formalisation open |
| (unnumbered) | Blueprint V1.1 + Change-log files | US-041 / all CO text | NOT FOUND | **OPEN — DOCS** | Still NOT FOUND |
| (unnumbered) | Missing DEV personas for denials | US-012, US-015 | API proofs | **OPEN — TECHNICAL** (test env) | Unchanged |
| (unnumbered) | R02/R36/R37 label alignment | US-012 | Guard uses Matrix labels | **RESOLVED (role naming)** | Owner correction 2026-12-07: R05=Principal, R10=Faculty (Matrix V3.0) |

---

## 3. What was **not** silently closed

- CC-01…CC-04 remain **PARK** at the **source-contract** layer.  
- No Shared Audit college READ claimed.  
- No IADM-07 college checklist READ claimed.  
- No Document/Evidence Storage ownership assignment beyond “Document/Evidence Storage Service” as the named owner role in decisions (concrete CampXSync service binding still OPEN).  
- No retention durations.  
- No new permission keys.  
- Gateway limiter (CO-16/CO-28) remains open.

---

## 4. Owner-decision blockers vs technical blockers

| Category | Items |
|---|---|
| Business decision blockers cleared (for planning) | Visibility/access matrices for US-028/031/032/033; metadata vs payload; SoD/review vocabulary; remediation workflow shape; notes model; mandatory ZIP |
| Still blocking implementation | Shared Audit READ (proposal only); IADM-07 applicability READ (proposal only); STM-06 binding + ZIP; IAM key approval/activation; metadata DDL approval; retention durations/enforcer name; Blueprint/Change-log absence |
