# CADM-07 — STM-06 Storage Capability Assessment

**Status:** Assessment + proposed binding — **STM-06 is not approved as CADM-07 evidence owner merely because it exists**  
**Preferred foundation (owner direction):** Evaluate STM-06 document-service  
**ZIP responsibility (owner):** Document/Evidence Storage Service  
**Implementation / ZIP build:** Not authorised in this wave  

---

## 1. Service identity (verified)

| Item | Value | Evidence |
|---|---|---|
| Service | `document-service` (STM-06) | `services/student-services/document-service` |
| Port | `:8098` | Stack / AGENTS.md |
| Gateway | Document routes under student/document domain | Gateway config |
| Domain today | Student lifecycle documents | `DocumentDomainService`, `doc.documents` with `college_id` |

---

## 2. Capability matrix

| Capability | Existing implementation | Gap | Required decision |
|---|---|---|---|
| 1. Evidence classification & ownership | Classification column / document types for **student** docs (`PostgresDocumentPersistence`, doc types) | No CADM-07 **compliance evidence** classification or ownership binding | Owner: approve STM-06 as CADM evidence owner **or** reject; define classification codes |
| 2. College / department scope | `college_id` on documents; `requireCampusMatch` on actor | **No department** references in document-service source — HOD dept ZIP needs external trusted dept source (e.g. CADM-04) + storage contract | Owner + STM-06: how dept scope is attached/enforced for US-037 |
| 3. Upload contract | Upload path in `DocumentDomainService` + controller | Not exposed as CADM-07 evidence submission API; student-centric actor model | Formal CADM consumer contract (HMAC/gateway) |
| 4. Download / signed links | `SignedDownloadTokenService` + `issueSignedDownloadUrl` / `resolveSignedDownload`; `SIGNED_URL_TTL_SECONDS` in domain | TTL exists for student docs; CADM evidence TTL/revocation must be confirmed | Publish signed-link TTL + revoke semantics for CADM |
| 5. File type validation | `ALLOWED_MIME_TYPES` + blocked extensions / magic-byte checks in `DocumentDomainService` | CADM evidence allowlist may differ — **do not invent** final list | Storage owner approves CADM allowlist |
| 6. Max size | `MAX_FILE_SIZE_BYTES = 10MB` | May be insufficient/wrong for compliance evidence | Storage owner approves CADM max size |
| 7. Malware scanning | `ControlledMalwareScanAdapter` / `MalwareScanPort`; fail closed if scan fails | Confirm required for all CADM evidence uploads | Keep fail-closed; confirm adapter in DEV/prod configs |
| 8. Secure object retrieval | Bucket via `DocumentStorageConfig` / `SupabaseStorageHttpClient` | CADM must not receive permanent public URLs | Contract: short-lived links only |
| 9. ZIP generation | **NOT FOUND** in document-service | Mandatory for US-037 | Storage owner implements ZIP; per-file ACL checks |
| 10. Export size limits | **NOT FOUND** for ZIP | Need max members / max bytes | Owner + storage approve limits |
| 11. Legal hold / retention | Document `retention_policy_code` + `getRetentionInfo` with in-code `RET_*` cutoffs; **no `legal_hold` in document-service** | Not CADM-evidence-bound; legal-hold absent in STM-06 | Retention design (`RETENTION_LIFECYCLE_DESIGN.md`); owner bind CADM evidence policy |
| 12. Audit attribution | Document domain has its own audit patterns | CADM-07 must also write Shared Audit for submission/download | Dual attribution rules in CADM-07 + storage |
| 13. Partial failure handling | Upload flows reject on malware failure | Orphaned-file handling for “storage OK / CADM metadata fail” **not** CADM-specified in STM-06 | Contract: compensating delete or quarantine + never report CADM success |

---

## 3. Suitability verdict

| Question | Verdict |
|---|---|
| Can STM-06 be the **preferred foundation**? | **Yes — conditionally** |
| Is STM-06 already the formal CADM-07 evidence owner? | **No** |
| Minimum to become suitable | (1) Owner formal binding decision; (2) CADM evidence classification + college/dept scope contract; (3) CADM upload/download API surface (or documented reuse of STM-06 endpoints with CADM actors); (4) **ZIP generation** with per-file authz; (5) signed-link policy; (6) orphan/partial-failure protocol; (7) allowlist/size approved for compliance evidence |

If STM-06 is rejected: **Owner decision required** for an alternate Document/Evidence Storage Service — do **not** build a new storage service in CADM-07.

---

## 4. Proposed formal service-binding contract (draft)

**Label:** Proposed design — External approval required (STM-06 owner) + Owner decision required.

### CADM-07 → Storage

| Operation | Expected behaviour |
|---|---|
| `storeEvidence(college, actor, controlRef, bytes, metadata)` | Validate type/size; malware scan; store bytes; return `documentId` + metadata; no public URL |
| `issueDownload(college, actor, documentId, purpose)` | Recheck authz; short-lived link; audit |
| `buildZip(college, actor, documentIds[], deptScope?)` | Per-id authz; HOD dept filter; return zip handle / short-lived link |
| `deleteOrQuarantine(documentId)` | Only storage-owned; used for orphan compensation — never CADM-07 silent byte delete outside protocol |

### CADM-07 responsibilities

- Store **submission metadata + document reference only** (no bytes).  
- Orchestrate workflow; fail closed if metadata write fails after storage success (orphan protocol).  
- Enforce R04/R31 submit; R10/R08 no default submit; download/export permissions per owner decisions.

---

## 5. Classification

| Item | Label |
|---|---|
| STM-06 student document platform | **Verified existing** |
| ZIP / CADM binding | **NOT FOUND** / **Owner decision required** |
| This binding contract | **Proposed design** · **Implementation not authorised** |
