#!/usr/bin/env node
/**
 * Builds docs/reports/PENDING_RECONCILIATION.csv from PENDING_AND_BLOCKED_USER_STORIES.csv
 * using Wave 1A–1E / Wave 2 / Wave 3 decisions for this pass (2026-12-05).
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
const src = fs.readFileSync(path.join(root, 'docs', 'reports', 'PENDING_AND_BLOCKED_USER_STORIES.csv'), 'utf8');

function parseCsv(text) {
  const rows = [];
  let row = [];
  let cur = '';
  let inQ = false;
  for (let i = 0; i < text.length; i++) {
    const ch = text[i];
    if (inQ) {
      if (ch === '"' && text[i + 1] === '"') {
        cur += '"';
        i++;
      } else if (ch === '"') {
        inQ = false;
      } else {
        cur += ch;
      }
    } else if (ch === '"') {
      inQ = true;
    } else if (ch === ',') {
      row.push(cur);
      cur = '';
    } else if (ch === '\n') {
      row.push(cur);
      if (row.length > 1 || row[0]) rows.push(row);
      row = [];
      cur = '';
    } else if (ch !== '\r') {
      cur += ch;
    }
  }
  if (cur.length || row.length) {
    row.push(cur);
    rows.push(row);
  }
  return rows;
}

function csvEscape(v) {
  const s = String(v ?? '');
  if (/[",\n\r]/.test(s)) return `"${s.replace(/"/g, '""')}"`;
  return s;
}

const rows = parseCsv(src);
const header = rows[0];
const idx = Object.fromEntries(header.map((h, i) => [h.replace(/^"|"$/g, ''), i]));

/** @type {Record<string, {newStatus:string, wave:string, evidence:string, note:string}>} */
const decisions = {};

function set(id, newStatus, wave, evidence, note) {
  decisions[id] = { newStatus, wave, evidence, note };
}

// --- Closed without work ---
set('CADM-02-US-025', 'HELD', 'Closed-without-work', 'Cadm02SupabaseAuthAdapterTest (resend NOT_SUPPORTED)', 'Owner/provider limit: Supabase Auth has no invitation resend; no UI control. Not applicable for V1.');
set('IADM-02-US-031', 'HELD', 'Closed-without-work', 'Owner D2 park note in CampXSync_IADM-02_User_Stories.csv', 'Parked by owner decision (D2) — no V1 consumer.');
set('IADM-02-US-038', 'HELD', 'Closed-without-work', 'DELEGABLE_CATALOGUE_DECISION.md (first catalogue has no delegable setting apply path)', 'Deferred for first release: no college-owned setting to apply via IADM-02 write.');
set('CADM-03-US-028', 'Test-verified (technical story)', 'Closed-without-work', 'Cadm03UnconfirmedTimeoutTest', 'Already accepted as Test-verified; live fault injection not required (shared DB tx).');
set('CADM-01-US-020', 'HELD', 'Closed-without-work', 'DELEGABLE_CATALOGUE_DECISION.md + US-028 empty delegated settings', 'Deferred: first catalogue holds no delegable setting for College Admin manage.');

// --- Wave 1A ---
set('CADM-05-US-029', 'Test-verified (technical story)', '1A', 'GatewayRateLimiterTest + GatewayRateLimitIntegrationTest (429 + Retry-After; health exempt; per-user)', 'API Gateway in-memory rate limiter (per instance). Service-level limiter remains defence-in-depth.');
set('CADM-06-US-028', 'Test-verified (technical story)', '1A', 'GatewayRateLimiterTest + GatewayRateLimitIntegrationTest; Cadm06S2RunHistoryAndPerfTest serviceRateLimitAndMeasuredP95For25Results', 'Gateway rate limiter closes prior carry-over; service-level 429 and p95 remain proven.');

// --- Wave 1B technical ---
const t = (id, evidence, note) => set(id, 'Test-verified (technical story)', '1B', evidence, note);
t('IADM-02-US-002', 'PlatformConfigScaffoldTest (module 21/21 PASS 2026-12-05)', 'Own service :8100, gateway prefix /api/v1/iadm/02, health — no user screen.');
t('IADM-02-US-004', 'SLICE_S1_DEMO_REPORT.md durable audit (D9) + audit.events; module suite PASS', 'Durable audit or no success — technical.');
t('IADM-02-US-005', 'SLICE_S1_DEMO_REPORT.md cfg.config_drafts/versions FORCE RLS; module suite PASS', 'Reuse storage; draft isolation.');
t('IADM-02-US-006', 'S2_GAP_EVIDENCE.json idempotentPublish; module suite PASS', 'Retry-safe draft/decide/publish/rollback.');
t('IADM-02-US-021', 'SLICE_S3_DEMO_REPORT.md service identity via iam.api_clients; module suite PASS', 'Consumer service identity contract.');
t('CADM-01-US-002', 'CLOSE_OUT_REPORT.md :8107 gateway /api/v1/cadm/01; cadm-01 suite 23/23 PASS', 'Separate CADM-01 service behind Gateway.');
t('CADM-01-US-003', 'GATEWAY_HEADER_PROOF.md; TENANT_PARAMETER_SWEEP.md compliance in CADM-01 path', 'College scope from verified identity only.');
t('CADM-01-US-004', 'S0_RLS_PROOF.md; cadm-01 suite PASS', 'Least-privilege / RLS — technical.');
t('CADM-01-US-005', 'Cadm01PermissionMatrixTest; S0_KEYS_AND_HASH.md', 'Additive permission keys.');
t('CADM-02-US-007', 'US007_SERVICE.md; Cadm02HealthAndHmacTest; cadm-02 suite 75/75 PASS', 'Own service behind Gateway.');
t('CADM-02-US-008', 'US008_SCOPE.md; CollegeScopeGuardTest', 'College scope from verified identity.');
t('CADM-02-US-011', 'US011_HANDOVER_GATE.md; HandoverGateTest', 'Handover gate.');
t('CADM-02-US-012', 'US012_DURABLE_AUDIT.md; InviteAuditSequenceTest / DurableAuditWriterTest', 'Durable audit intent/outcome.');
t('CADM-02-US-013', 'US013_IDEMPOTENCY_VERSION.md; IdempotencyAndVersionTest', 'Idempotency and version checks.');
t('CADM-02-US-014', 'US014_AUTH_ADAPTER.md; Cadm02SupabaseAuthAdapterTest', 'Supabase Auth adapter (server-side).');
t('CADM-04-US-001', 'STEP0_REPORT.md', 'Read-only evidence report before build.');
t('CADM-04-US-008', 'Cadm04AuditAndPrivacyTest.scrubsPiiAndSecretsFromLogsAndErrors', 'No sensitive data in logs/errors.');
t('CADM-04-US-027', 'US027_ISOLATION_PROOF.md; CollegeScopeGuardTest / Cadm04ReadDesksTest', 'Other colleges never visible.');
t('CADM-04-US-031', 'FieldTierFilterTest.noFieldsAreEditableByCadm04InV1', 'College Admin cannot edit source-owned fields.');
t('CADM-04-US-050', 'Cadm04Controller bulk/export refused; overview bulkMaintenanceEnabled=false', 'Bulk maintenance absent in V1.');
t('CADM-04-US-052', 'CLOSE_OUT_REPORT.md cadm-04 21/21 Maven; frontend tsc 0', 'Nothing else broken (regression).');
t('CADM-04-US-053', 'CLOSE_OUT_REPORT.md; MODULE_STATUS_REGISTRY.csv CADM-04', 'Honest status report / registry.');
t('CADM-06-US-001', 'STEP0_REPORT.md; BUILD_REPORT.md; cadm-06 suite 16/16 PASS', 'Step 0 inspection.');
t('CADM-06-US-002', 'STEP0_REPORT.md §5–6; BUILD_REPORT.md', 'Source contract assessment CR-01/02/03.');
t('CADM-06-US-003', 'BUILD_REPORT.md :8112 GatewayConfig start_stack; Cadm06FoundationTest', 'Service skeleton/health.');
t('CADM-06-US-004', 'Cadm06FoundationTest; S0_MIGRATION_AND_HASH_PROOF.md; middleware.ts', 'Additive keys + allowlist guard.');
t('CADM-06-US-005', 'Cadm06FoundationTest.trustedScopeRejectsClientWideningAndMissingClaims', 'Trusted request context.');
t('CADM-06-US-006', '20261204200000_cadm06_foundation_keys_and_schema.sql FORCE RLS proof', 'Metadata-only storage.');
t('CADM-06-US-007', 'Cadm06FoundationTest.auditFailsClosedWhenUnavailable', 'Shared audit wiring.');
t('CADM-06-US-008', 'Cadm06S1RegistryAndScopeTest.realRegistryShipsEmptyAndRefusesIncompleteDefinitions', 'Empty approved registry.');
t('CADM-06-US-011', 'Cadm06S1RegistryAndScopeTest.emptyAllowlistDeniesAllFourEligibleRolesAndEmptyCatalogueMessageReturned', 'Empty allowlist denies all.');
t('CADM-06-US-013', 'Cadm06FoundationTest.trustedScopeRejectsClientWideningAndMissingClaims + FORCE RLS', 'College scope fails closed.');
t('CADM-06-US-016', 'Cadm06S1RegistryAndScopeTest.parameterValidatorRejectsUnknownMalformedOutOfRangeAndInjection', 'Parameter validation.');
t('CADM-06-US-018', 'Cadm06S2RunHistoryAndPerfTest.synchronousRunPagingStatesAndHistoryVisibility (TIMED_OUT/100 cap)', 'Timeout and size bound.');
t('CADM-06-US-022', 'Cadm06S2RunHistoryAndPerfTest (PARTIAL_SOURCE_DATA)', 'Partial result only when source says so.');
t('CADM-06-US-024', 'PostgresCadm06Repository / cadm06.report_run_history metadata-only', 'Run history metadata only.');
t('CADM-06-US-027', 'PostgresCadm06Repository (cadm06.* only)', 'Read-only; no other-domain DB.');
t('CADM-06-US-030', 'Cadm06S3ControlsAndProhibitionsTest.enableDisableDefaultsDisabledAndRefusesOwnerDisabled', 'Cannot enable unpublished.');
t('CADM-06-US-034', 'Cadm06S3ControlsAndProhibitionsTest.tenCollegeAdminProhibitionsReturnNotFoundOrDenied', '10 College Admin prohibitions.');
t('CADM-06-US-041', 'DurableAuditWriter + live audit.events (BUILD_REPORT.md)', 'Audit of privileged actions/denials.');
t('CADM-06-US-043', 'Cadm06S4ExportScheduleAndLogTest.noSyntheticRowMarkersAppearInLogsOrErrors (positive control + log absence; Wave 1C)', 'No report data in logs.');
t('CADM-06-US-045', 'BUILD_DEFAULTS.md + BUILD_REPORT.md', 'Build defaults and carry-over list.');

// Wave 1B user-facing with existing headed evidence
set('CADM-01-US-019', 'Demo-verified', '1B', 'cadm01_s2_headed.mjs / DEMO_S2.md (profile validation + cadm01-unsaved-warning); ProfileFieldValidationTest', 'Screen already existed; headed S2 pack covers validation/unsaved warning.');
set('CADM-04-US-024', 'Demo-verified', '1B', 'cadm04_proof_pass_headed.mjs / evidence/headed (contact masking); FieldTierFilterTest', 'Headed directory desks show role-based contact masking.');
set('CADM-04-US-034', 'Demo-verified', '1B', 'headed 05_r04_quality_queue.png; Cadm04QualityAndLinksTest ACCOUNT_WITHOUT_PERSON', 'Quality queue headed step.');
set('CADM-04-US-035', 'Demo-verified', '1B', 'headed quality pack; Cadm04QualityAndLinksTest POSSIBLE_DUPLICATE_*', 'Duplicate student finding type + desk.');
set('CADM-04-US-037', 'Demo-verified', '1B', 'headed 06_r04_corrections.png; Cadm04QualityAndLinksTest 11 finding types', 'Other data-quality findings desk.');
set('CADM-04-US-039', 'Demo-verified', '1B', 'Cadm04QualityAndLinksTest.us038_us039_enforcesFindingLifecycleStateMachine; headed quality flow', 'Finding lifecycle on desk.');
set('CADM-06-US-035', 'Demo-verified', '1B', 'cadm06_headed_proof.mjs steps 04_r04_catalogue_and_arrangement + 05_synthetic_banner (RESULTS.json 16/16)', 'Report detail / approved parameters on /college/reports.');

// Wave 1C (also strengthens US-043 above)
set('CADM-06-US-013', 'Test-verified (technical story)', '1B+1C', 'Cadm06FoundationTest + scripts/dev/cadm06_bff_college_id_reject_proof.mjs (CADM06_CLIENT_COLLEGE_ID_REJECTED)', 'BFF now rejects client collegeId (department case already proven).');

// Wave 1D
set('CADM-01-US-007', 'Demo-verified', '1D', 'HttpIadm02EffectiveConfigClient + cfg.effective.college.view; CLOSE_OUT US-014 Demo-verified S03 headed; EFFECTIVE_COLLEGE_VIEW_KEYS_HASH.json', 'Effective-configuration contract exists in IADM-02; CADM-01 maps IADM rows (no local compose). Prior Partial gate cleared.');
set('CADM-04-US-047', 'Partial', '1D', 'STEP0_REPORT.md D/queue gap; Cadm04QualityAndLinksTest link SoD; no CADM-02 operator queue; R38 absent from .env.audit', 'Gap named: CADM-02/shared IAM has no operator link-request queue endpoint; Provisioning/IAM Operator (R38) persona missing. Local CADM-04 store/UI only.');

// Wave 2 carry-over (personas still missing)
set('CADM-05-US-025', 'Partial', '2', 'Cadm05AllNineDeniedRolesAndPerfTest (API); PERSONAS_TO_SEED.md', 'API denials proven; headed browser for missing roles R02/R07/R24/R28/R34/R35/R38/R39 still needs owner seed.');
set('CADM-06-US-012', 'Partial', '2', 'API 11-role denial + headed 6 roles; PERSONAS_TO_SEED.md', 'Missing DEV accounts for R02/R07/R24/R28/R34/R35/R38/R39 block full headed denial pack.');
set('CADM-04-US-009', 'Partial', '2', 'Cadm04RateLimiter + GatewayRateLimiterTest (gateway reason closed); PERSONAS_TO_SEED.md; Academic assigned-classes gap', 'Gateway rate limiter now present; still Partial for missing personas and Academic assigned-classes contract.');
set('CADM-04-US-049', 'Partial', '2', 'PERSONAS_TO_SEED.md; CLOSE_OUT_REPORT.md synthetic pack notes', 'Synthetic demo pack needs seeded personas (R08 dept / R28 / R38) for full headed pack.');

// Wave 3 — document only (leave status honest)
const w3 = (id, status, evidence, note) => set(id, status, '3', evidence, note);
[
  'CADM-02-US-009','CADM-02-US-015','CADM-02-US-018','CADM-02-US-019','CADM-02-US-031','CADM-02-US-035','CADM-02-US-037',
  'CADM-04-US-013','CADM-04-US-040'
].forEach((id) => w3(id, 'Partial', 'OWNER_DECISIONS_NEEDED.md § Head of Department department-scope', 'Blocked on ACD-01 department-scope contract + R08 department seed (Wave 3).'));
[
  'CADM-04-US-011','CADM-04-US-018','CADM-04-US-036','CADM-04-US-043','CADM-04-US-015','CADM-04-US-032','CADM-04-US-028'
].forEach((id) => {
  if (id === 'CADM-04-US-028') {
    w3(id, 'Test-verified (technical story)', 'CollegeScopeGuardTest deny list includes R28/R38/…', 'Allowlist denial proven in automated test; owner may later widen allowlist (setting change, not rebuild).');
  } else if (id === 'CADM-04-US-015' || id === 'CADM-04-US-032') {
    w3(id, 'Partial', 'OWNER_DECISIONS_NEEDED.md § HRM / source contracts', 'Still needs Academic/HRM or owner attribute decision.');
  } else {
    w3(id, 'HELD', 'OWNER_DECISIONS_NEEDED.md § HRM-01', 'HRM-01 / source intake not built.');
  }
});
[
  'CADM-05-US-011','CADM-05-US-013','CADM-05-US-020'
].forEach((id) => w3(id, 'HELD', 'OWNER_DECISIONS_NEEDED.md § Campus rooms', 'No room-owning service / DECOMMISSIONED status.'));
[
  'CADM-05-US-014','CADM-05-US-016','CADM-05-US-018'
].forEach((id) => w3(id, 'Partial', 'OWNER_DECISIONS_NEEDED.md § Campus rooms', 'Campus views OK; rooms/availability still blocked.'));
[
  'CADM-06-US-036','CADM-06-US-037','CADM-06-US-038'
].forEach((id) => w3(id, 'HELD', 'OWNER_DECISIONS_NEEDED.md § Reporting held', 'No owner-approved report definition / bounded source contract.'));
w3('CADM-06-US-039', 'API-ready', 'Cadm06S4ExportScheduleAndLogTest.exportGateAlwaysDeniesRealAndDefaultSynthetic; headed step 10_export_denial', 'Export denied by default until IADM-05 export policy approved (Wave 3).');
[
  'IADM-02-US-033','IADM-02-US-034','IADM-02-US-035','IADM-02-US-036','IADM-02-US-037','IADM-02-US-042','IADM-02-US-043','IADM-02-US-044','IADM-02-US-045','IADM-02-US-046','IADM-02-US-047','IADM-02-US-048'
].forEach((id) => {
  const built = 'Inspected: DELEGABLE_CATALOGUE_DECISION.md OWNER-APPROVED 30 Nov 2026; delegation code present in DEV (CollegeDelegation*). Pending CSV "build after approve" is stale — already built; awaiting owner approval phrase / close-out, not rebuild.';
  if (id === 'IADM-02-US-033' || id === 'IADM-02-US-048') {
    w3(id, 'Partial', built, 'Report/close-out items wait owner approval phrase (Wave 3). Do not rebuild.');
  } else if (id === 'IADM-02-US-042' || id === 'IADM-02-US-047') {
    w3(id, 'Partial', built + ' iadm02_delegation_headed.mjs exists', 'Renewal film / headed close-out wait owner approval (Wave 3).');
  } else {
    w3(id, 'API-ready', built, 'Built in DEV; Wave 3 holds owner approval / CADM-01 consumer wiring decisions.');
  }
});
w3('IADM-03-US-009', 'Partial', 'IADM-03_FINAL_REPORT.md', 'Delegation create works; no downstream consumer (Wave 3).');
w3('IADM-03-US-010', 'Partial', 'IADM-03_FINAL_REPORT.md', 'Revoke/expire works; no downstream enforcer (Wave 3).');
w3('IADM-05-US-017', 'Partial', 'IADM-05_S4_Report.md G-08', 'Domain execution simulator only (Wave 3).');
w3('IADM-05-US-028', 'Partial', 'IADM-05_S4_Report.md G-08', 'Contract endpoints without real domain owners (Wave 3).');
w3('IADM-06-US-021', 'Partial', 'IADM-06_S4_Report.md F-01', 'View-only outcome policy decision needed (Wave 3).');
w3('IADM-07-US-009', 'Partial', 'IADM-07_S4_Report.md', 'No live enforcing-service contract (Wave 3).');
w3('STM-03-EN-007', 'Partial', 'STM_IMPLEMENTATION_TRACEABILITY.csv', 'STM-03..06 done; STM-07..10 operational readiness deferred (Wave 3).');
w3('STM-06-EN-003', 'Partial', 'ControlledMalwareScanAdapter liveEndpoint=false', 'Live antivirus deferred (Wave 3).');
w3('STM-CROSS-EN-014', 'Partial', 'STM_IMPLEMENTATION_TRACEABILITY.csv', 'Cross-module STM-07..10 readiness deferred (Wave 3).');

const outRows = [
  ['Story ID', 'Plain-language story name', 'Old status', 'New status', 'Evidence', 'Wave', 'Note'],
];
const missing = [];
for (let i = 1; i < rows.length; i++) {
  const r = rows[i];
  if (!r || r.length < 3) continue;
  const id = r[idx['Story ID']];
  const title = r[idx['Story Title']];
  const oldStatus = r[idx['Current Status']];
  const d = decisions[id];
  if (!d) {
    missing.push(id);
    outRows.push([id, title, oldStatus, oldStatus, 'NO DECISION MAPPED — review', '?', 'Carry-over: unmapped in generator']);
  } else {
    outRows.push([id, title, oldStatus, d.newStatus, d.evidence, d.wave, d.note]);
  }
}

const outPath = path.join(root, 'docs', 'reports', 'PENDING_RECONCILIATION.csv');
fs.writeFileSync(outPath, outRows.map((r) => r.map(csvEscape).join(',')).join('\n') + '\n', 'utf8');

const counts = {};
for (const r of outRows.slice(1)) {
  counts[r[3]] = (counts[r[3]] || 0) + 1;
}
const oldCounts = {};
for (const r of outRows.slice(1)) {
  oldCounts[r[2]] = (oldCounts[r[2]] || 0) + 1;
}
console.log(JSON.stringify({ rows: outRows.length - 1, missing, newCounts: counts, oldCounts }, null, 2));
if (missing.length) process.exit(2);
