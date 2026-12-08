# CADM-07 — Required Contract and Test Register

**Date:** 2026-12-07  
**Last update:** Dependency Establishment Wave — proposal docs linked; contracts still **not published**  
**Mode:** Planning register — required contracts are **not** claimed to exist as production APIs  
**STEP0 baseline:** CC-01…CC-04 = PARK; Shared Audit college READ **NOT FOUND**; IADM-07 college applicability **NOT FOUND**

### Proposal index (drafts only)

| Proposal | File |
|---|---|
| Shared Audit college READ | `SHARED_AUDIT_CONTRACT_PROPOSAL.md` |
| IADM-07 control READ | `IADM07_CONTROL_READ_CONTRACT_PROPOSAL.md` |
| STM-06 assessment / binding | `STM06_STORAGE_CAPABILITY_ASSESSMENT.md` |
| Metadata schema | `CADM07_METADATA_SCHEMA_DESIGN.md` |
| IAM / assignments | `CADM03_IAM_ASSIGNMENT_DESIGN.md` |
| Retention | `RETENTION_LIFECYCLE_DESIGN.md` |
| Remediation / notes | `REMEDIATION_AND_INVESTIGATION_CONTRACTS.md` |

---

## 1. Contracts required

| Contract required | Owning service | Expected behaviour | Linked stories | Source status |
|---|---|---|---|---|
| College-scoped Shared Audit **READ** (list) | Shared Audit Service (IADM-08 ≠ substitute) | College filters; pagination; empty vs unavailable | US-031 | Proposal drafted; API **NOT FOUND** |
| Shared Audit **event detail / reference lookup** | Shared Audit Service | Read-only by event id; no mutation | US-028, US-031 | Proposal drafted; API **NOT FOUND** |
| Shared Audit **WRITE** for CADM-07 actions | Shared Audit (`audit.log_event` **EXISTS**) | Fail closed; safe payloads | US-028, US-033…US-037 | **Verified existing** write path |
| IADM-07 published-control + **college applicability READ** | IADM-07 | Applicable controls; version/withdrawal | US-032 | Proposal drafted; college API **NOT FOUND** |
| Document/Evidence Storage — upload + object access | STM-06 preferred if bound | Validate/store; document ref; malware; no public URLs | US-033 | STM-06 **PARTIAL**; binding open |
| Document/Evidence Storage — download + short-lived link | Same | Expiring links; recheck auth | US-037 | STM-06 signed download **EXISTS**; CADM policy open |
| Document/Evidence Storage — **ZIP bulk export** | Same | Per-file ACL; HOD dept-only | US-037 | **NOT FOUND** in STM-06 |
| Storage retention / legal-hold / deletion | Storage + Institute Admin | Hold blocks delete; CADM-07 no independent byte delete | US-033, US-037 | CADM binding **NOT FOUND** |
| IAM assignment: reviewer / approver on canonical roles | CADM-03 / IAM | Assignment-based; no new roles | US-034…037 | CADM-03 delegation **EXISTS**; CADM-07 purposes open |
| CADM-07 compliance **metadata** stores | CADM-07 | Metadata + refs only; RLS | US-028, US-033…036 | Schema **proposed**; tables **ABSENT** |
| Platform **retention enforcement** | Platform service (**unnamed**) | Durations TBD | US-028, US-036 | Enforcer/duration **OWNER-OPEN** |

---

## 2. Permission / IAM gaps (do not invent keys)

Activated constrained-V1 keys today: `cadm07.view`, `cadm07.search`, `cadm07.checklist.view`, `cadm07.history.view-all`, `cadm07.history.view-own`.

| Needed behaviour | Suggested mapping approach (gap only) | Status |
|---|---|---|
| History college-wide vs own | Existing `history.view-all` / `history.view-own` | Keys exist; **grant matrix must follow updated US-028** (R31 → view-all) |
| Real search / checklist R04+R31 only | Existing `search` / `checklist.view` | Keys exist; **deny R05 Principal, R10 Faculty, R08 HOD** on those features |
| Evidence submit | No activated write/evidence key | **IAM GAP — owner/IAM must approve key names** |
| Evidence review / approve | No activated keys | **IAM GAP** |
| Remediation initiate/assign/close | No activated keys | **IAM GAP** |
| Investigation notes | No activated keys | **IAM GAP** |
| Download / export (incl. ZIP) | No activated export keys | **IAM GAP**; view must not imply download |

---

## 3. Required tests (positive / negative / security)

### US-028 — Compliance Activity History
| Class | Tests |
|---|---|
| Positive | R04/R31 list college metadata; R10 Faculty + R08 HOD list own-only; open detail via audit-event reference when authorised |
| Negative | Cross-college deny; unauthenticated deny; request never returns evidence bytes or full audit payload |
| Security | CADM-07 cannot mutate referenced audit event; retention misconfig fails closed |

### US-031 — College Audit Event Search and Detail
| Class | Tests |
|---|---|
| Positive | R04/R31 search/detail within college; empty message; unavailable message |
| Negative | R05 Principal / R10 Faculty / R08 HOD deny; other roles deny; unknown filters rejected; synthetic fixture absent from real results |
| Security | Client college/tenant headers ignored; append-only mutation denied; no direct SQL fallback |

### US-032 — Published Control Checklist
| Class | Tests |
|---|---|
| Positive | R04/R31 checklist/detail; latest published version; withdrawn excluded from active |
| Negative | R05 Principal / R10 Faculty / R08 HOD deny; unavailable ≠ empty; no local authoring |
| Security | No invented mandatory/due fields when source omits them |

### US-033 — Evidence Submission
| Class | Tests |
|---|---|
| Positive | R04/R31 submit; metadata+document ref stored; audit recorded; confirmation ref |
| Negative | R05 Principal / R10 Faculty / R08 HOD default deny; disallowed type/size; public URL absent |
| Security | Storage OK + CADM-07 metadata fail ⇒ not success; orphan handling; audit unavailable ⇒ fail closed; no bytes in CADM-07 DB |

### US-034 — Evidence Review and Separation of Duties
| Class | Tests |
|---|---|
| Positive | Assigned reviewer recommend; authorised approver final; Accepted/Rejected/More info with reason |
| Negative | Self-review/self-approve deny; unassigned R10 Faculty deny; R08 default deny; edit after lock deny |
| Security | Concurrent edit vs approve race; rejected preserved; notify path; audit fail closed |

### US-035 — Remediation Tracking
| Class | Tests |
|---|---|
| Positive | Legal transitions Open→…→Closed; Returned; Reopened when authorised |
| Negative | Illegal transition deny; assignee self-close deny; creator auto-close deny; cross-college assign deny |
| Security | Control withdrawal does not delete remediation; full transition history; audit each change |

### US-036 — Investigation Notes
| Class | Tests |
|---|---|
| Positive | R04/R31 create/view college notes; assigned participant add note |
| Negative | Unassigned deny; edit others’ notes deny; delete permanent deny; attachment attempt deny |
| Security | Notes never mutate shared audit events; immutable after closure; no cross-college; no default export |

### US-037 — Evidence Download and Export
| Class | Tests |
|---|---|
| Positive | Explicit download grant; short-lived link; ZIP with only authorised files; HOD dept-only ZIP |
| Negative | View-without-download; other-dept HOD deny; expired/revoked deny; unapproved format |
| Security | Unavailable storage message; failed download not marked success; every attempt auditable where supported; no public links |

---

## 4. Fixture / DEV constraints

- Opt-in fixtures remain DEV-only (`CADM07_TEST_SYNTHETIC_*`).  
- Real-source tests must never assert fixture IDs as production events/controls.  
- Missing DEV personas → API matrix proofs (existing constrained V1 pattern).
