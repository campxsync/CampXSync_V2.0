# CADM-07 — IADM-07 Published Control College READ Contract Proposal

**Status:** Proposed design — **not** a published production contract  
**Consumer:** US-032 — Published Control Checklist  
**Authoritative publisher:** IADM-07 Security & Compliance (`:8105`, `/api/v1/iadm/07`)  
**Implementation:** Not authorised in this wave  

---

## 1. Verified existing capabilities

| Capability | Status | Evidence |
|---|---|---|
| IADM-07 service + gateway | **Verified existing** | `iadm-07-security-compliance-service`; gateway `/api/v1/iadm/07` |
| Published standards list | **Verified existing** | `GET .../standards`; `sec.security_standards`; statuses include PUBLISHED / SUPERSEDED (`RegisterLifecycleEngine`) |
| Standards fields (sample) | **Verified existing** | Includes version, status, effective_at, review_due_at (see `SecurityDomainService` transitions) |
| Control assessments list | **Incomplete for CADM-07** | `GET .../controls` → `listControlAssessments` — **institute_id** scope, assessment rows — not college applicability checklist |
| R04 college desk | **Incomplete** | Frontend `/api/college/security` → posture summary + published standards; register detail denied (`denySummaryDetail`) |
| CADM-07 consumer interface | **Verified existing** | `PublishedControlReadContract` + `StubPublishedControlReadContract` (empty/unavailable only on real path) |
| College-applicability published-control READ | **NOT FOUND** | STEP0 CC-02 PARK; no college applicability API located |

---

## 2. Proposed READ contract (US-032)

### 2.1 Publisher / approver

| Role | Responsibility |
|---|---|
| IADM-07 owning team | Publish college-applicability control READ |
| CADM-07 | Read-only consumer; **no** create/edit/approve/publish of controls |

**External approval required:** IADM-07 service owner + security architecture.

### 2.2 Proposed response fields

Display **only** if IADM-07 authoritatively publishes them (owner decision). Do not invent:

| Field | Notes |
|---|---|
| Control name and reference | Required |
| Description | If published |
| Applicable academic/administrative area | If published |
| Mandatory/optional classification | If published — else omit |
| Effective date | If published |
| Due date | If published — else omit |
| Publication status | Required (e.g. PUBLISHED / WITHDRAWN or IADM-07 vocabulary) |
| Version identity | Required for lifecycle |
| Link / id for authoritative detail | Required |

### 2.3 Lifecycle behaviour

| Event | CADM-07 behaviour |
|---|---|
| Updated control | Show latest published version from IADM-07 |
| Withdrawn / superseded | Stop presenting as active applicable requirement |
| Historical refs | Preserve when source provides; never silent rewrite/delete in CADM-07 |
| Applicability | Determined solely by IADM-07 — CADM-07 must not compute applicability |

### 2.4 Access (CADM-07 enforcement)

- R04 — College Administrator, R31 — Registrar: college-wide read-only.  
- R05 — Principal, R10 — Faculty, R08 — HOD: **no access** through this feature.  

### 2.5 Empty vs unavailable

| Condition | Status | Message (US-009) |
|---|---|---|
| Success, no applicable controls | EMPTY | “No compliance controls published for this college.” |
| IADM-07 unreachable | UNAVAILABLE | “Control catalogue unavailable.” |

### 2.6 Pagination

Align with CADM-07 list caps (default 25 / hard 100) unless IADM-07 publishes different limits — consumer must not exceed publisher caps.

---

## 3. Gaps requiring IADM-07 owner decisions

1. Exact resource path and permission keys for college consumers (cannot reuse institute assessment `iadm07.register.read` for R04 summary-only).  
2. College applicability data model (which table/view; how college binds to controls).  
3. Whether standards vs controls catalogue is the correct source — assessments are **not** sufficient.  
4. Withdrawal vocabulary alignment (SUPERSEDED vs WITHDRAWN).  

---

## 4. Classification

| Item | Label |
|---|---|
| This document | **Proposed design** |
| College applicability API | **External approval required** · **Implementation not authorised** |
| CADM-07 local control authoring | **Forbidden** |
