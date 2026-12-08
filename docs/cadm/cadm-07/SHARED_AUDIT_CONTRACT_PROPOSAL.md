# CADM-07 — Shared Audit College-Scoped READ Contract Proposal

**Status:** Proposed design — **not** a published production contract  
**Consumers:** US-031 (search/detail), US-028 (event reference lookup)  
**Authoritative store:** Shared Audit (`audit.events` via `audit.log_event`)  
**Implementation:** Not authorised in this wave  

---

## 1. Verified existing capabilities

| Capability | Status | Evidence |
|---|---|---|
| Append-only write via `audit.log_event` | **Verified existing** | `DurableAuditWriter.java` (CADM-07); peers in other modules |
| Fail-closed when audit unavailable | **Verified existing** | `DurableAuditWriter.AuditUnavailableException` |
| CADM-07 consumer interface shape | **Verified existing** | `SharedAuditReadContract.java` (`search`, `getEvent`) |
| Empty vs unavailable semantics | **Verified existing** (stub) | `ContractReadResult` EMPTY/UNAVAILABLE; `StubSharedAuditReadContract` |
| Platform/tenant search (IADM-08) | **Incomplete for CADM-07** | `OpsDomainService.searchAudit` — tenant/platform scope; filters `from`/`to`/`actionLike`/`tenantId`/`denialOnly`; **does not filter `college_id`**; R04 denied on IADM-08 audit keys |
| Safe list fields (IADM-08) | **Verified existing** (platform path) | API maps to `eventId`, `eventTime`, `actor`, `action`, `target`, `outcome`, `correlationId`, `institute` (tenant) — **no `college_id` / `detail` in response** |
| `audit.events.college_id` column | **Verified existing** (schema) | `Scripts_V3.0/20_tables.sql` — nullable `college_id`; index `ix_events_college_id`; RLS `events_select` can use college perms |
| CADM-07 write populates `p_college` | **Incomplete** | `DurableAuditWriter` passes **10th arg NULL**; puts `collegeId` in `detail` JSON only — college READ must define whether to use column, detail fallback, or both (CADM-02/03 readers use `college_id OR detail->>'collegeId'`) |
| College-scoped published READ for CADM-07 | **NOT FOUND** | Stub only; no gateway route to a college audit-read publisher |
| Direct SQL readers in CADM-02/03 | **EXISTS — forbidden for CADM-07 reuse** | STEP0 / US-025 |

---

## 2. Proposed college-scoped READ contract

### 2.1 Publisher / approver

| Role | Responsibility |
|---|---|
| Shared Audit / platform audit service owner | Design, publish, operate college READ API |
| IADM-08 | Remains **platform/institute oversight** — not a substitute college contract |
| CADM-07 | **Consumer only** via `SharedAuditReadContract` adapter |

**External approval required:** Shared Audit service owner + security architecture review.

### 2.2 Identity and college scope

- College, actor, role from gateway-verified context only.  
- Client-supplied college/tenant/department **rejected** (CADM-07 `CollegeScopeGuard` pattern).  
- Results limited to the trusted college; no cross-college comparison.  

### 2.3 Search (US-031)

**Proposed filters** (accept only if publisher confirms field availability in `audit.events` / safe projection):

| Filter | Owner decision (business) | Source note |
|---|---|---|
| Date range | Required | IADM-08 already requires range |
| User (principal) | Required | Map to `principal_id` if published |
| Module | Required | Map to `resource_type` / action namespace — **publisher must confirm** |
| Action | Required | `action` / ILIKE — IADM-08 pattern |
| Record reference | Required | Map to `resource_id` — **publisher must confirm** |
| Outcome | Required | Map to `status` / payload outcome — **publisher must confirm** |

**Pagination / sort (proposed):**

- Default page size 25; hard cap 100 (CADM-07 constrained V1 convention).  
- Sort: `event_time DESC` unless publisher publishes alternatives.  
- Unknown filters → reject (fail closed).

### 2.4 Detail and reference lookup

| Operation | Behaviour |
|---|---|
| `getEvent(college, eventId)` | Return approved safe fields if event in college scope |
| US-028 reference lookup | Same detail path; CADM-07 stores **event id reference only**, never full payload copy |
| Mutation | **Forbidden** — append-only; CADM-07 must not UPDATE/DELETE `audit.events` |

**Proposed safe detail fields** (align with IADM-08 safe projection unless publisher expands):

`eventId`, `eventTime`, `principalId`, `action`, `resourceType`, `resourceId`, `status` (outcome), `correlationId`, `tenantId`, plus **collegeId** once published on the contract.

Original audit details beyond safe projection: only if publisher authorises an expanded detail mode.

### 2.5 Empty vs unavailable

| Condition | Contract status | CADM-07 UX (US-009) |
|---|---|---|
| Success, zero rows | EMPTY | “No audit events match the selected scope and filters.” |
| Source down / timeout / auth failure to publisher | UNAVAILABLE | “Audit source unavailable. Try again later.” |
| Never | Soft-empty masking of errors | Forbidden (CADM-03 soft-empty anti-pattern) |

### 2.6 Authorisation and denials

- CADM-07 enforces R04/R31 search access (owner decision); R05/R10/R08 denied on this feature.  
- Publisher may additionally require a service credential / HMAC from gateway.  
- Denials of CADM-07 privileged views continue via `audit.log_event` (`DurableAuditWriter` actions).  

### 2.7 Synthetic fixtures

- Fixtures remain on synthetic path only (`StubSharedAuditReadContract` / `SyntheticFixtureSource`).  
- Real contract responses must never include `CADM07_TEST_SYNTHETIC_*`.

---

## 3. Gaps requiring publisher confirmation

1. **College scope semantics:** column `college_id` **EXISTS** but CADM-07 writes currently leave it NULL (detail-only). Publisher must require writers to set `p_college` **and/or** define a published view that resolves college from column + safe detail — CADM-07 must not copy CADM-02/03 direct-SQL fallback as its contract.  
2. Exact mapping for module / record / outcome filters.  
3. Max search window (IADM-08 uses `maxWindowDays`).  
4. Service endpoint path and HMAC consumer model for CADM-07 (IADM-08 remains platform/institute oversight only).  
5. Whether safe detail may expose more than IADM-08’s current projection for authorised college consumers.  

---

## 4. Classification

| Item | Label |
|---|---|
| This document | **Proposed design** |
| College READ API | **External approval required** + **Implementation not authorised** |
| CADM-07 duplicate audit DB | **Forbidden** (owner + architecture) |
