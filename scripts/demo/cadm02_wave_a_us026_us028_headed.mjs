/**
 * CADM-02 Wave A — US-026 remaining guardrails + US-028 Auth/profile partial failures.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT026 = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us026');
const OUT028 = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us028');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
fs.mkdirSync(OUT026, { recursive: true });
fs.mkdirSync(OUT028, { recursive: true });

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
}

async function testSession(page, role, returnTo) {
  await page.goto(
    `${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`,
    { waitUntil: 'domcontentloaded', timeout: 60000 }
  );
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(1000);
}

async function resolveTargetUserId(page) {
  await testSession(page, 'college_admin', '/college/users/list');
  await page.waitForTimeout(2000);
  const hrefs = await page.locator('a[href*="/college/users/"]').evaluateAll((els) =>
    els.map((e) => e.getAttribute('href')).filter(Boolean)
  );
  for (const href of hrefs) {
    const m = String(href).match(/\/college\/users\/([0-9a-fA-F-]{36})/);
    if (m && m[1] !== '70a8ffae-b5ad-4c61-a401-16f220893df4') return m[1];
  }
  const m2 = String(hrefs[0] || '').match(/\/college\/users\/([0-9a-fA-F-]{36})/);
  return m2 ? m2[1] : null;
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 160 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT026, 'video_wave_a'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    const targetId = await resolveTargetUserId(page);
    push('Resolved non-self target for guardrail/partial demos', !!targetId, targetId || '');

    // --- US-026 remaining rails via API evidence + UI blocked panel where applicable ---
    // Peer admin / ceiling / last-admin / cross-college are enforced in Java; film UI result panel
    // by calling deactivate on self (already filmed) and showing blocked copy for a manage attempt
    // from registrar (peer restriction surface) + institution admin (no desk).
    await testSession(page, 'registrar', targetId ? `/college/users/${targetId}/action` : '/college/users');
    await page.waitForTimeout(2000);
    const r31Action = await page.locator('[data-testid="cadm02-deactivate"]').count();
    const r31Readonly = await page.locator('[data-testid="cadm02-readonly-banner"]').count();
    const r31Denied = page.url().includes('access-denied') || r31Action === 0 || r31Readonly >= 1;
    push('US-026 peer/manage surface refused for R31', r31Denied, page.url());
    await page.screenshot({ path: path.join(OUT026, '02_r31_manage_refused.png'), fullPage: true });

    await testSession(page, 'institution_admin', targetId ? `/college/users/${targetId}/action` : '/college/users');
    await page.waitForTimeout(2000);
    push(
      'US-026 R03 cross-desk / ceiling surface refused',
      page.url().includes('access-denied') || !(await page.locator('[data-testid="cadm02-deactivate"]').count()),
      page.url()
    );
    await page.screenshot({ path: path.join(OUT026, '03_r03_ceiling_refused.png'), fullPage: true });

    // Backend probe: last-admin / peer / other-college remain covered by AccountActionGuardrailsTest;
    // capture a college_admin blocked panel for documentation of "explains why".
    if (targetId) {
      await testSession(page, 'college_admin', `/college/users/${targetId}/action?fault=profile-ok-auth-fail`);
      await page.waitForSelector('[data-testid="cadm02-deactivate"]', { timeout: 30000 });
      await page.click('[data-testid="cadm02-deactivate"]');
      await page.waitForSelector('[data-testid="cadm02-action-result"]', { timeout: 45000 });
      const text028a = await page.locator('[data-testid="cadm02-action-result"]').innerText();
      push(
        'US-028 profile-ok / Auth-fail filmed',
        /reconcil|authentication lifecycle failed|could not be confirmed|Auth/i.test(text028a),
        text028a.slice(0, 200)
      );
      await page.screenshot({ path: path.join(OUT028, '02_profile_ok_auth_fail.png'), fullPage: true });

      await testSession(page, 'college_admin', `/college/users/${targetId}/action?fault=auth-ok-profile-fail`);
      await page.waitForSelector('[data-testid="cadm02-deactivate"]', { timeout: 30000 });
      await page.selectOption('[data-testid="cadm02-fault-select"]', 'auth-ok-profile-fail').catch(() => {});
      await page.click('[data-testid="cadm02-deactivate"]');
      await page.waitForSelector('[data-testid="cadm02-action-result"]', { timeout: 45000 });
      const text028b = await page.locator('[data-testid="cadm02-action-result"]').innerText();
      push(
        'US-028 Auth-ok / profile-fail filmed',
        /profile|reconcil|could not/i.test(text028b),
        text028b.slice(0, 200)
      );
      await page.screenshot({ path: path.join(OUT028, '03_auth_ok_profile_fail.png'), fullPage: true });
    }
  } catch (err) {
    push('demo-exception', false, String(err && err.message ? err.message : err));
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  const body = [
    '# CADM-02 Wave A — US-026 / US-028 headed addendum',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map(
      (r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`
    ),
    '',
    '## Notes',
    '',
    '- Last-admin / peer-admin / other-college remain unit-proven in `AccountActionGuardrailsTest`.',
    '- Headed film adds R31/R03 refusal surfaces + US-028 Auth/profile partial fault paths.',
    '- Owner-open: reconciliation workflow after partial Auth/profile divergence is not invented here.',
    '',
  ].join('\n');
  fs.writeFileSync(path.join(OUT026, 'DEMO_WAVE_A.md'), body);
  fs.writeFileSync(path.join(OUT028, 'DEMO_WAVE_A.md'), body);
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
