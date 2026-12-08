# Project Pending Work and Dependency Register

**Consolidated across platform** (not CADM-only). Deduplicated with cross-refs.  
**Tip context:** `b7822ca1` + LPR divergence.

## Legend

**Priority bands:** CRITICAL blockers · Demo blockers · Production blockers · Future enhancements

## Critical / structural

| ID | Area | Description | Evidence | Status | Priority | Dependencies | Blocker / owner | Next action |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| P-001 | Branches | No single SoR branch (JAVA vs LPR) | Branch recon | OWNER DECISION REQUIRED | CRITICAL | — | Owner merge plan | Declare SoR / integrate landing |
| P-002 | CADM-07 | Registry Built vs missing service/UI | Gap supplement; git cat-file | CONFLICTING | CRITICAL | Shared audit, IADM-07 | Blueprints missing | Implement or correct registry + remove nav |
| P-003 | DB | Applied migration set on DEV unknown | No live inspect | NOT VERIFIED | CRITICAL | Scripts_V3.0 | Access/process | Owner-supervised schema audit |
| P-004 | Prod | Wave 11 cutover halted | PROGRESS.md | BLOCKED | CRITICAL (prod) | Security gates | Explicit auth | Keep halted |
| P-005 | Architecture | Residual `@/lib/db` consumers | git grep JAVA | PARTIAL | HIGH | Gateway cutover | — | Finish cutovers |

## Required before first coherent college demo (JAVA tip)

| ID | Area | Description | Status | Priority | Notes |
| --- | --- | --- | --- | --- | --- |
| P-010 | Stack | start_stack + Gateway + needed CADM/STM/ACD | DOCUMENTED scripts | HIGH | Windows-centric; **STM-02/03/05 + ADM-02 not auto-started** — manual launch for those demos |
| P-010a | Registry | Stale “no UI” gaps for ACD-02/03/07/08/09 | CONFLICTING vs `page.tsx` | MEDIUM | Correct registry CSV |
| P-011 | Personas | `.env.audit` accounts for demo roles | DOCUMENTED | HIGH | Missing denial personas PARTIAL |
| P-012 | CADM-07 nav | Broken Audit & Compliance links | NOT OPERATIONAL | HIGH | Hide until built |
| P-013 | Rooms | CADM-05 rooms HELD | BLOCKED | MEDIUM | Facilities ownership deferred |
| P-014 | Reports | CADM-06 CR-01..03 HELD | BLOCKED | MEDIUM | Empty catalogue expected |
| P-015 | HRM | Faculty directory fail-closed | BLOCKED | HIGH | Owner do-not-build HRM-01 |
| P-016 | G-R04-01 | ACD R04 write cutover held | BLOCKED | MEDIUM | Needs explicit cutover auth |
| P-017 | Landing | Demo needs LPR assets separately | CONFLICTING branches | MEDIUM | P-001 |

## Required before production

| ID | Area | Description | Status | Priority |
| --- | --- | --- | --- | --- |
| P-020 | Security | Cross-tenant penetration suite | NOT STARTED | CRITICAL |
| P-021 | Security | Eliminate residual FE SQL or lock least privilege | PARTIAL | CRITICAL |
| P-022 | IADM-05 | Export policy path | BLOCKED | HIGH |
| P-023 | CADM-08 | Secret facility + retention | BLOCKED | HIGH |
| P-024 | Monitoring | Intelligence Layer live delivery | NOT VERIFIED | HIGH |
| P-025 | Mobile | Android/iOS clients | NOT STARTED | MEDIUM |
| P-026 | FIN/EXM/CAM | Domain services beyond schemas | NOT STARTED | HIGH (product scope) |
| P-027 | Backup/RPO | Documented recovery drills | NOT VERIFIED | HIGH |
| P-028 | CI | Full suite + headed on release tags | NOT VERIFIED as gate | HIGH |

## Future / enhancement

| ID | Area | Description | Status |
| --- | --- | --- | --- |
| P-030 | CADM-09 | Unassigned | NOT STARTED |
| P-031 | CADM-08 | STU/subject import adapters | NOT STARTED |
| P-032 | AI-01 / COMM-01 | Placeholder services | NOT STARTED |
| P-033 | Kafka | Deferred integrations | DOCUMENTED deferred |
| P-034 | Live AV | Malware scanning infrastructure | Do-not-build default |

## Dependency map (summary)

```
IADM-01 (tenants/colleges) → CADM-* college desks
IADM-02/03 → CADM-02/03 access
IADM-05 export policy → CADM-06/08 exports
IADM-07 controls → CADM-07 CC-02 (when built)
ACD-01 bulk ← CADM-08 course import
ACD-01 hod-scope ← CADM-04/02/06 consumers
HRM-01 → CADM-04 faculty richness
Shared audit → all privileged actions; CADM-07 CC-01
STM-* ↔ ACD attendance/roster
Gateway → all Java services
Scripts_V3.0 → all RLS/RBAC
```

## Dedup notes

Issues repeated across CADM close-outs (missing personas, gateway limiter historically, export policy) consolidated into P-011, rate-limit now partially addressed (REPORTED), P-022.
