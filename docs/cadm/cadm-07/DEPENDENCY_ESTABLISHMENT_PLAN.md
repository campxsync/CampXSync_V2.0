# CADM-07 — Dependency & Contract Establishment Plan

**Date:** 2026-12-07  
**Branch:** `feature/java-backend-integration`  
**Mode:** Documentation / design / contract drafting only  
**Not authorised:** HELD story implementation, migrations, permission activation, ZIP build, commits, pushes  
**Dev target:** `azulbaxszsqxymqmlwfe` · Production: untouched  

---

## 1. Purpose

Establish the technical and architectural foundations required to unblock:

| ID | Story |
|---|---|
| US-028 | Compliance Activity History |
| US-031 | College Audit Event Search and Detail |
| US-032 | Published Control Checklist |
| US-033 | Evidence Submission |
| US-034 | Evidence Review and Separation of Duties |
| US-035 | Remediation Tracking |
| US-036 | Investigation Notes |
| US-037 | Evidence Download and Export |

Owner architectural decisions accepted (do not reinterpret):

| Area | Direction |
|---|---|
| CADM-07 metadata | Dedicated additive CADM-07 schema **design** |
| Evidence storage | Evaluate STM-06 as preferred existing foundation |
| ZIP export | Storage service responsibility |
| Audit / controls / IAM | Shared Audit / IADM-07 / CADM-03 remain authoritative |
| Retention | Institute Admin defines; platform service enforces |
| R05 Principal | Excluded from US-028 by default |
| Remediation / notes | CADM-07 workflow / confidential domains |

---

## 2. Deliverable index

| Workstream | Deliverable | Status of this wave |
|---|---|---|
| A Shared Audit | `SHARED_AUDIT_CONTRACT_PROPOSAL.md` | Proposal drafted — **not published** |
| B IADM-07 | `IADM07_CONTROL_READ_CONTRACT_PROPOSAL.md` | Proposal drafted — **not published** |
| C STM-06 | `STM06_STORAGE_CAPABILITY_ASSESSMENT.md` | Assessment + binding proposal |
| D Metadata | `CADM07_METADATA_SCHEMA_DESIGN.md` | Design proposal — **no migration** |
| E IAM / CADM-03 | `CADM03_IAM_ASSIGNMENT_DESIGN.md` | Mapping proposal — **no keys created** |
| F Retention | `RETENTION_LIFECYCLE_DESIGN.md` | Matrix — durations **OWNER-OPEN** |
| G Remediation / notes | `REMEDIATION_AND_INVESTIGATION_CONTRACTS.md` | Domain contracts drafted |
| H Graph / readiness | `IMPLEMENTATION_DEPENDENCY_GRAPH.md` | Reassessed — stories remain BLOCKED |

---

## 3. Legend used in all proposals

| Label | Meaning |
|---|---|
| **Verified existing** | Confirmed in source |
| **Incomplete** | Exists but insufficient for CADM-07 |
| **Proposed design** | Documented here; not approved production contract |
| **External approval required** | Owning service / platform team must publish |
| **Owner decision required** | Product/owner must decide |
| **Implementation not authorised** | Must not code until separate authorisation |

---

## 4. Recommended approval sequence (after this wave)

1. Owner: approve or amend contract proposals + schema design + IAM key catalogue (names only).  
2. Shared Audit owner: publish college-scoped READ (Workstream A).  
3. IADM-07 owner: publish college-applicability control READ (Workstream B).  
4. Owner: formal STM-06 binding decision + ZIP scope (Workstream C).  
5. Owner: approve additive `cadm07` schema DDL design (Workstream D) — then separate migration auth.  
6. CADM-03/IAM: approve assignment model + key grants (Workstream E).  
7. Owner: retention durations + named enforcer (Workstream F).  
8. Re-run readiness gate → only then `IMPLEMENT CADM-07 HELD …`.

---

## 5. Explicit non-claims

- These documents are **not** production contracts.  
- No story is IMPLEMENTATION READY solely because a proposal exists.  
- Constrained V1 (`BUILD_REPORT.md`) remains the only implemented CADM-07 wave.
