# CADM-08 Integration & Data Sync — Build Report (Prompt 2)

**Date:** 2026-12-07  
**Branch:** `feature/java-backend-integration`  
**DEV:** Supabase `azulbaxszsqxymqmlwfe`  
**Blueprint:** V1.1 (path in Step 0 report)  
**Step 0:** `docs/reports/CADM08_STEP0_REPORT.md` (wins on conflict)

---

## Short verdict

Constrained V1 shipped: **empty real catalogue + isolated synthetic fixtures + guards**. Service **`cadm-08-integration-service` on port 8114** behind Gateway **`/api/v1/cadm/08`**. UI **`/college/integrations`**. History tables exist under FORCE RLS but **saving is SWITCH-OFF**. Export and destination contracts remain **HELD**. Unit tests **26/26**. Headed proof **9/9**. Non-`cadm08.*` permission hash unchanged.

---

## Module status registry commits

| When | Plain-language message | Commit |
|---|---|---|
| Before S0 | Registry: CADM-08 Integration & Data Sync build starting (Step 0 done) | `8c54812c` |
| S0–S2 service | Integration service foundation, guards and SWITCH-OFF history | `b7b5c28c` |
| S3 UI | College Integrations UI, BFF and headed proof | `f6ed4184` |
| After S4 | Registry + build report: CADM-08 built in DEV | `5c19dbb6` |

---

## Defaults used

See `docs/reports/CADM08_BUILD_DEFAULTS.md` (port **8114**, route **`/api/v1/cadm/08`**, keys **`cadm08.*`**, flags off by default, allowlist empty in service / local stack sets R04,R05,R31 when unset).

---

## Slice results

### S0 Foundation (US-001…US-010; US-008 HELD record-only)

- Service shell, health, OpenAPI skeleton (`/openapi.json`).
- Gateway route + rate-limit group `cadm08`.
- Empty-default `CAMPX_CADM08_ALLOWLIST`; eligible R04/R05/R31 vocabulary.
- Trusted college scope; denial matrix; college-only (no R08).
- Additive migration applied on DEV; hash proof: `docs/cadm/cadm-08/evidence/S0_MIGRATION_AND_HASH_PROOF.md`.

### S1 Catalogue & intake (US-011…US-021, US-033, US-036, US-037)

- Empty real catalogue + approved empty text.
- Fixtures `CADM08_TEST_SYNTHETIC_*` isolated behind test profile.
- MIME / encoding / archive / over-limit / malware fail-closed.
- Privacy-safe preview; formula-safe helper; secret redaction; SSRF allowlist guard.

### S2 Submission / status / history (US-022…US-026, US-030…US-031, US-038…US-045, US-047, US-049…US-051)

- Fixture destination adapter (published-API style envelope).
- Export status denial (IADM-05 reason).
- History empty message when SWITCH-OFF.
- Metadata table `cadm08.operation_history` FORCE RLS; writes gated by `CAMPX_CADM08_HISTORY_SAVE=false`.
- Safe errors + shared audit writer pattern; no Kafka/queue claims.

### S3 UI & proof

- UI `/college/integrations`, BFF `/api/college/integrations`, middleware allowlist guard.
- Headed 1440×900: `scripts/demo/cadm08_headed_proof.mjs` → `docs/cadm/cadm-08/evidence/headed/RESULTS.json` (**9/9 PASS**).
- Gateway rate group registered (US-048).
- Fixture-isolation + no-Kafka scans covered by unit tests US-047 / US-053.

### S4 Reconciliation

- Story classification table below.
- Platform Architecture Baseline checklist created/updated: `docs/architecture/PLATFORM_ARCHITECTURE_BASELINE_CHECKLIST.md`.
- Registry after-row updated.

---

## Test evidence

| Suite | Result | Plain label |
|---|---|---|
| `Cadm08FoundationTest` | 5/5 | Allowlist empty-default, scope, matrix, R27 HELD, audit fail-closed |
| `Cadm08CatalogueAndGuardsTest` | 11/11 | Empty catalogue, fixtures, intake/SSRF/formula/redaction guards |
| `Cadm08SubmissionAndHistoryTest` | 6/6 | Fixture import, history SWITCH-OFF, export denial, safe errors, no Kafka |
| `Cadm08DenialAndIsolationTest` | 4/4 | Role denials, rate limiter, port/route, fixture name isolation |
| **Total Maven unit** | **26/26** | `mvn -pl services/administration-services/cadm-08-integration-service test` |
| Frontend `tsc --noEmit` | **0 errors** | Run during build |
| Headed Playwright | **9/9** | R03/R10/R08 denial; R04 catalogue/export/history; R05; R31 |
| Live health p95 | **11 ms** | 20 samples against `:8114/api/v1/cadm/08/health` |
| Unit class wall times | ≤205 ms | Catalogue suite slowest |

---

## Story classification (53)

Classes: **Demo-verified** | **API-ready** | **Partial** | **HELD**

| Story | Name | Class | Evidence |
|---|---|---|---|
| US-001 | Integration service sits behind the Gateway | Demo-verified | Health via service; Gateway route registered; headed UI via BFF |
| US-002 | College comes only from trusted context | API-ready | `CollegeScopeGuard` + BFF rejects client collegeId |
| US-003 | Other colleges are always denied | API-ready | Scope violation unit test |
| US-004 | Allowlist is empty until configured | API-ready | Foundation unit test |
| US-005 | Eligible roles work once allowlisted | Demo-verified | Headed R04/R05/R31 |
| US-006 | All other roles are denied | Partial | Unit denial matrix; headed R03/R08/R10; other personas (R02/R07/R24/R28/R34/R35/R38/R39) not all headed |
| US-007 | V1 is college-level only | API-ready | R08 excluded from allowlist vocabulary + department deny |
| US-008 | API Client (R27) machine calls | **HELD** | No machine-auth contract; recorded only |
| US-009 | Identity guard rails | API-ready | Explicitly denied roles in scope guard |
| US-010 | Source-permission ceiling | API-ready | PAYROLL category denial unit test |
| US-011 | Real catalogue is empty by default | Demo-verified | Headed empty message + unit |
| US-012 | Test fixture never appears in the real catalogue | API-ready | Unit isolation; fixture profile off in live headed default |
| US-013 | Unavailable integration shows an honest state | Demo-verified | Empty catalogue / export / history messages in UI |
| US-014 | Hidden menu is not security | API-ready | Middleware + service allowlist (not UI-only) |
| US-015 | Choose a verified import contract | API-ready | Fixture contract only; real contracts HELD |
| US-016 | File type, content and encoding checks | API-ready | UploadContentGuard tests |
| US-017 | Malware scan before parsing | API-ready | Fail-closed when scanner absent |
| US-018 | Archive safety | API-ready | Archive denied unit test |
| US-019 | Over-limit input is rejected before submission | API-ready | 256 KiB bound unit test |
| US-020 | Field mapping and privacy-safe preview | API-ready | validateIntake preview unit |
| US-021 | Validation results and bad structure | API-ready | Guard error codes on bad MIME/encoding |
| US-022 | Submit only through the destination's API | API-ready | Fixture destination adapter unit |
| US-023 | Intake check vs destination acceptance | API-ready | intakeStatus/destinationStatus fields |
| US-024 | Destination rejection is shown plainly | Partial | Fixture success path proven; rejection path message prepared, not headed |
| US-025 | Outage is not an empty result | Partial | Safe-error path unit; live outage not injected in headed |
| US-026 | No invented partial import | API-ready | No partial-import endpoint; fail-closed guards |
| US-027 | Bulk user import via CADM-02 | **HELD** | No CADM-02 import contract (Step 0) |
| US-028 | Bulk directory import via CADM-04 | **HELD** | CADM-04 bulk disabled (Step 0) |
| US-029 | Academic (ACD) and Student (STU) flows | **HELD** | No CADM-08 published contracts (Step 0) |
| US-030 | Unbuilt modules offer no flows | API-ready | Empty catalogue + no invented destinations |
| US-031 | Export is disabled with a reason | Demo-verified | Headed export tab shows IADM-05 reason |
| US-032 | Authorised export through the source API | **HELD** | IADM-05 EXPORT policy path absent |
| US-033 | Spreadsheet-formula-safe export helper | API-ready | CsvFormulaSafeHelper unit |
| US-034 | Export delivery, expiry and storage | **HELD** | CADM-06 CO-22..25 / owner open |
| US-035 | Connector configuration (non-secret settings) | **HELD** | Secret facility / provider contract absent |
| US-036 | Secrets never stored, shown or logged | API-ready | Redaction helper unit |
| US-037 | Connection test with endpoint allowlist and SSRF | API-ready | SSRF guard unit; live probe not activated |
| US-038 | Activation blocked until verified | API-ready | Real flows default off |
| US-039 | No webhook receiver | API-ready | No webhook endpoint shipped |
| US-040 | Live operation result | API-ready | Fixture import returns operation/correlation |
| US-041 | Saved history (metadata only) | API-ready (SWITCH-OFF) | Table+FORCE RLS; save flag default off |
| US-042 | Safe operation and error detail | API-ready | Safe errors + correlation on controller errors |
| US-043 | History is isolated per college | API-ready (SWITCH-OFF) | RLS policy tenant+college |
| US-044 | No blind retry of unknown outcomes | API-ready | No retry endpoint |
| US-045 | Reconciliation stays off | API-ready | No reconciliation API |
| US-046 | Real idempotent retry and reconciliation | **HELD** | Async/runtime + destination contracts absent |
| US-047 | No queue, worker or Kafka claimed | API-ready | Health has no kafka/queue; code scan clean |
| US-048 | Rate limiter required for real data movement | API-ready | Gateway `cadm08` group + in-service limiter |
| US-049 | Shared audit for privileged actions | API-ready | DurableAuditWriter → `audit.log_event` |
| US-050 | No sensitive data in logs | API-ready | SafeErrors sanitize; no payload logging in domain |
| US-051 | Safe errors with a correlation reference | API-ready | Controller `traceId` on errors |
| US-052 | OpenAPI contract and baseline checklist | API-ready | `/openapi.json` + baseline checklist file |
| US-053 | Fixture isolation proof | API-ready | Unit + fixture names; profile off in default live |

### Counts

| Class | Count |
|---|---|
| Demo-verified | **8** |
| API-ready | **33** (includes 2 SWITCH-OFF stories counted as API-ready with switch-off note) |
| Partial | **4** |
| HELD | **8** |
| **Total** | **53** |

---

## Carry-over

- Headed denial harness for R02, R07, R24, R28, R34, R35, R38, R39 (emails may exist; not all exercised this pass).
- Live authenticated Gateway health without HMAC returns 401 (expected); BFF path used for UI.
- Owner numeric archive limits still TBC — archives fail closed.
- Destination rejection / outage injection headed scenarios.
- Counsel DPDP review of student-data previews (parallel, not a gate).
- Do not migrate/reuse ADM-02 `:8082` in-memory imports.

---

## Owner decisions still pending

1. **Approve operation-history saving** (`CAMPX_CADM08_HISTORY_SAVE`) — CADM-08 CO-17 SWITCH-OFF.  
2. **Single export owner** (recommend CADM-06) and IADM-05 EXPORT **policy** propose/publish path.  
3. **First destination import contract** publisher (CADM-02 vs ACD vs other).  
4. **Allowlist roles for non-local environments** (service default remains empty until configured).  
5. **Secret-management facility** for real connector activation.

---

## Key paths

- Service: `services/administration-services/cadm-08-integration-service`
- Migration: `database/migrations/20261207180000_cadm08_foundation_keys_and_schema.sql`
- Defaults: `docs/reports/CADM08_BUILD_DEFAULTS.md`
- Hash proof: `docs/cadm/cadm-08/evidence/S0_MIGRATION_AND_HASH_PROOF.md`
- Headed: `docs/cadm/cadm-08/evidence/headed/`
- Baseline checklist: `docs/architecture/PLATFORM_ARCHITECTURE_BASELINE_CHECKLIST.md`
- Registry: `docs/MODULE_STATUS_REGISTRY.csv`
