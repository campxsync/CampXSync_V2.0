# CADM-02 Wave C Final — US-032 Assignment-End Evidence

**Date:** 2026-12-02  
**DEV:** `azulbaxszsqxymqmlwfe`  
**Mode:** Synthetic soft-end of one `iam.role_assignments` row (no shared `role_permissions` changes)

---

## Fixture

| Field | Value |
|---|---|
| Synthetic user | `ba77b8f7-ab32-46bd-85d2-5aade3526880` (`dev.admin@campxsync.test` / Auth `dev-admin@campx.com`) |
| Assignment id | `a0000000-0000-0000-0000-000000000003` |
| Tenant / college | `a000…0001` / `a000…0002` |
| Role | `COLLEGE_ADMIN` (`4f4730d1-…`) |
| Original `valid_to` | `2027-10-21` |
| Soft-end `valid_to` | `2026-12-01` (yesterday relative to run) |
| Peer College Admin | `70a8ffae-b5ad-4c61-a401-16f220893df4` (`campxsync@gmail.com`) |
| Protected op | `POST /api/v1/cadm/02/invite/audit-sequence` (HMAC loopback as actor) |

Snapshot: `docs/cadm/cadm-02/evidence/wave_c/us032/00_assignment_snapshot.json`

---

## Safeguard checklist

| # | Safeguard | Result |
|---|---|---|
| 1 | One disposable synthetic R04 | PASS — ba77 only |
| 2 | Intended DEV tenant/college | PASS |
| 3 | Unique assignment row | PASS — single id filter |
| 4 | Complete original capture | PASS — snapshot JSON |
| 5 | Protected op ALLOWED before | PASS — HTTP 409 `authCalled:true` (manage exercised; Auth validation conflict unrelated) |
| 6 | Soft-end only that assignment | PASS — UPDATE by id+user+tenant+college |
| 7 | Same user refused after | PASS — HTTP 403 `CADM02_AUTHORITY_REVOKED`; `iam.has_permission` = false |
| 8 | Peer unaffected during | PASS — peer `has_permission` true; peer invite-audit `authCalled:true`; headed invite reachable |
| 9 | Restore original `valid_to` | PASS — restored `2027-10-21`, `deleted_at` null |
| 10 | Synth permission restored | PASS — `has_permission` true; invite-audit `authCalled:true` |
| 11 | Peer remains unaffected | PASS |
| 12 | Before/during/after evidence | PASS — see paths below |

**Note on `row_version`:** Triggers increment `row_version` on each UPDATE. Functional authority fields (`valid_to`, `deleted_at`, grants) were restored. Exact `row_version=1` could not be frozen without disabling triggers (not authorized).

**Not done:** Shared `iam.role_permissions` delete; new revocation architecture; real-user identities.

---

## Evidence paths

| Phase | Artifact |
|---|---|
| Snapshot | `evidence/wave_c/us032/00_assignment_snapshot.json` |
| During synth 403 | `evidence/wave_c/us032/during_api_synth.json` |
| During peer allow | `evidence/wave_c/us032/during_api_peer.json` |
| Headed peer | `evidence/wave_c/us032/03_peer_invite_during_synth_ended.png` + `video/` |
| After restore | `evidence/wave_c/us032/after_api_synth.json`, `DEMO_AFTER.md` |
| Phase demos | `DEMO_DURING.md`, `DEMO_AFTER.md` |

SQL permission probes (MCP): synth_before=true; synth_during=false; peer_during=true; synth_after=true.

---

## Headed limitation

No approved browser password for the synthetic Auth user (`dev-admin@campx.com`). Actor refuse proven via CADM-02 loopback HMAC as that `userId` (same `requireManagePermission` / `iam.has_permission` path as BFF). Peer browser session filmed during soft-end.

---

## Status recommendation

US-032 acceptance for assignment-end / mid-session authority withdraw: **PASS** on synthetic soft-end path.  
Prior DEV `fault=revoked` UI film retained as complementary UI copy evidence.

**Proposed story status:** **COMPLETE** for Release-1 assignment-end criterion under approved soft-end model (subject to owner acceptance of headed limitation above). If owner requires headed film **as the synthetic actor**, retain **PARTIAL** until a disposable Auth password/session is authorized.
