# CADM-07 HELD Implementation — Wave Status

**Date:** 2026-12-07  
**Branch:** `feature/java-backend-integration`  
**Dev DB:** `azulbaxszsqxymqmlwfe`  
**Authority:** Owner IMPLEMENT authorisation (supersedes prior HELD STOP)

## Wave 1 — Foundations (working)

| Capability | Status | Evidence |
|---|---|---|
| Additive `cadm07` schema + RLS | **Applied on DEV** | Migration `20261207180000_cadm07_held_foundations.sql` via Supabase `apply_migration` |
| Extended IAM keys (evidence/remediation/notes/authority) | **Applied** | 16 `cadm07.*` permissions present; Principal/HOD search+checklist grants removed |
| Shared Audit college READ functions | **Applied** | `audit.search_events_for_college`, `audit.get_event_for_college` |
| IADM-07 college applicability + READ fns | **Applied** | `sec.college_control_applicability`, `sec.list/get_published_controls_for_college` |
| DurableAuditWriter `p_college` | **Implemented** | 10th arg now passes trusted college id |
| Live Shared Audit / IADM-07 contracts | **Implemented** | `LiveSharedAuditReadContract`, `LivePublishedControlReadContract` wired when DB present |
| Permission matrix / allowlist (R10; R05 exclusions) | **Implemented** | Unit assertions updated; CADM-07 suite green |
| STM-06 CADM-07 binding + ZIP | **Implemented (code)** | `uploadCadm07Evidence`, download-token, export-zip, legal-hold helpers + tests |

## Wave 2 — Evidence (API present; end-to-end pending stack)

| Story | Status | Notes |
|---|---|---|
| US-033 Submission | **API + metadata path** | `POST /evidence` → STM-06 then `cadm07.evidence_submission`; fails closed if metadata fails after storage |
| US-034 Review / SoD | **API** | Assignment grant required; self-review denied; separate approve endpoint |
| US-037 Download / ZIP | **API** | Download token + ZIP via STM-06; HOD requires trusted dept from CADM-04 |

## Wave 3 — Workflows (API present)

| Story | Status | Notes |
|---|---|---|
| US-028 History | **API** | College-wide R04/R31; own-only R10/R08; **R05 denied** |
| US-031 Audit search | **Live contract** | Filters expanded; college column enforced in SQL functions |
| US-032 Checklist | **Live contract** | Published+non-withdrawn applicability only |
| US-035 Remediation | **API** | Create/transition/history on `cadm07.remediation*` |
| US-036 Notes | **API** | Append-only correction via supersede; IMMUTABLE lock |

## Tests run

| Suite | Result |
|---|---|
| `mvn test -pl …/cadm-07-audit-compliance-service` | **PASS** (23 tests) |
| `mvn test -pl …/document-service -Dtest=Cadm07EvidenceStorageTest` | **PASS** (5 tests) |

## Incomplete / next increments

1. Seed DEV `sec.college_control_applicability` + headed demo against live stack.
2. Frontend/BFF ungating for history/evidence/remediation/notes panels.
3. Retention duration still **owner-open** — enforce via Institute Administration policy when value published; no hardcoded durations.
4. Cross-college / RLS integration tests against live DEV.
5. No commit/push performed.

## Owner decisions still open (isolated)

- Exact retention duration / named enforcing platform service (preserve data until configured).
