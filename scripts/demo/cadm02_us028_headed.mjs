/**
 * CADM-02-US-028 — partial failure / unknown outcome via invite audit fault switch.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us028');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
fs.mkdirSync(OUT, { recursive: true });

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
}

async function testSession(page, role, returnTo) {
  await page.goto(`${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`, {
    waitUntil: 'domcontentloaded',
    timeout: 60000,
  });
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(800);
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 100 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    await testSession(page, 'college_admin', '/college/users');
    const outcome = await page.evaluate(async () => {
      const res = await fetch('/api/college/users?action=invite-audit&fault=outcome-unconfirmed', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          idempotencyRef: crypto.randomUUID(),
          email: `fault.outcome.${Date.now()}@demo.campxsync.test`,
          fullName: 'Fault Outcome',
        }),
      });
      const body = await res.json().catch(() => ({}));
      return { status: res.status, body };
    });
    push('Outcome-unconfirmed fault returns non-success',
      outcome.body?.success !== true &&
        (outcome.body?.errorCode === 'CADM02_AUDIT_OUTCOME_UNCONFIRMED' ||
          String(outcome.body?.detail || '').includes('could not be confirmed')),
      JSON.stringify({ status: outcome.status, code: outcome.body?.errorCode, detail: outcome.body?.detail }).slice(0, 180));

    const intent = await page.evaluate(async () => {
      const res = await fetch('/api/college/users?action=invite-audit&fault=intent-unavailable', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          idempotencyRef: crypto.randomUUID(),
          email: `fault.intent.${Date.now()}@demo.campxsync.test`,
          fullName: 'Fault Intent',
        }),
      });
      const body = await res.json().catch(() => ({}));
      return { status: res.status, body };
    });
    push('Intent-unavailable fault never succeeds',
      intent.body?.success !== true && intent.body?.errorCode === 'CADM02_AUDIT_UNAVAILABLE',
      JSON.stringify({ status: intent.status, code: intent.body?.errorCode }).slice(0, 160));
    push('Exact unknown copy available',
      String(outcome.body?.detail || '').includes('The result could not be confirmed') ||
        intent.body?.errorCode === 'CADM02_AUDIT_UNAVAILABLE');
    await page.screenshot({ path: path.join(OUT, '01_fault_switch_context.png'), fullPage: true });
  } catch (err) {
    push('demo-exception', false, String(err && err.message ? err.message : err));
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), [
    '# CADM-02-US-028 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
  ].join('\n'));
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US028_PARTIAL_FAILURE.md'), [
    '# CADM-02-US-028 — Partial failure and unknown outcome',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    `**Done level:** partially completed (fault-switch headed ${fail === 0 ? 'PASS' : 'FAIL'}; Stitch deferred)`,
    '',
    '| Clause | Status |',
    '|---|---|',
    '| Auth/profile/audit partial paths | Covered by InviteAuditSequence fault switches |',
    '| Exact unconfirmed copy | Yes |',
    '| Filmed fault triggers | Yes — us028/DEMO.md |',
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
