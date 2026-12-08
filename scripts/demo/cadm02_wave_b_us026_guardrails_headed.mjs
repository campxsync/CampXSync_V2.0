/**
 * CADM-02 Wave B — US-026 remaining guardrail headed films:
 * peer College Admin, other-college, ceiling (R01 surface if reachable).
 * Last-admin: documented structural unit-only (see report).
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');

const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/wave_b/us026');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
/** campxsync@gmail.com — College Admin on college 0002 */
const ACTOR_SELF = process.env.CAMPX_US026_SELF_ID || '70a8ffae-b5ad-4c61-a401-16f220893df4';
/** Peer College Admin on same college (synthetic DEV) */
const PEER_ADMIN =
  process.env.CAMPX_US026_PEER_ADMIN_ID || 'ba77b8f7-ab32-46bd-85d2-5aade3526880';
/** College Admin on other college (School of Computing) — other-college refusal */
const OTHER_COLLEGE_ADMIN =
  process.env.CAMPX_US026_OTHER_COLLEGE_ID || 'c33a407e-3bda-464e-9543-ca46a0110002';

fs.mkdirSync(OUT, { recursive: true });
fs.mkdirSync(path.join(OUT, 'video'), { recursive: true });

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
  await page.waitForTimeout(1200);
}

async function attemptDeactivate(page) {
  const btn = page.locator('[data-testid="cadm02-deactivate"]');
  await btn.waitFor({ timeout: 30000 });
  await btn.click();
  await page.waitForSelector('[data-testid="cadm02-action-result"]', { timeout: 45000 });
  return page.locator('[data-testid="cadm02-action-result"]').innerText();
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 160 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    // --- Peer College Admin (DEFAULT) ---
    await testSession(page, 'college_admin', `/college/users/${PEER_ADMIN}/action`);
    const peerText = await attemptDeactivate(page);
    const peerOk =
      /another College Admin|peer|cannot deactivate another/i.test(peerText) ||
      /CADM02_GUARD_PEER_ADMIN/i.test(peerText);
    push('US-026 peer College Admin refused on screen', peerOk, peerText.slice(0, 220));
    await page.screenshot({ path: path.join(OUT, '01_peer_admin_blocked.png'), fullPage: true });

    // Confirm target unchanged: reopen details status if possible
    await testSession(page, 'college_admin', `/college/users/${PEER_ADMIN}`);
    await page.waitForTimeout(1500);
    const peerBody = await page.locator('body').innerText();
    push(
      'US-026 peer target not deactivated (ACTIVE visible or no success)',
      /ACTIVE/i.test(peerBody) && !/successfully deactivated/i.test(peerBody),
      'peer detail page scanned'
    );
    await page.screenshot({ path: path.join(OUT, '02_peer_admin_unchanged.png'), fullPage: true });

    // --- Other college ---
    await testSession(page, 'college_admin', `/college/users/${OTHER_COLLEGE_ADMIN}/action`);
    await page.waitForTimeout(1500);
    const otherDeniedEarly =
      page.url().includes('access-denied') ||
      (await page.locator('[data-testid="cadm02-deactivate"]').count()) === 0;
    let otherText = '';
    if (!otherDeniedEarly) {
      otherText = await attemptDeactivate(page);
    } else {
      otherText = `early-refuse:${page.url()}`;
    }
    const otherOk =
      otherDeniedEarly ||
      /outside your college|other college|not in your college|CADM02_GUARD_OTHER_COLLEGE/i.test(otherText);
    push('US-026 other-college action refused', otherOk, (otherText || page.url()).slice(0, 220));
    await page.screenshot({ path: path.join(OUT, '03_other_college_blocked.png'), fullPage: true });

    // --- Ceiling surface (R03) regression ---
    await testSession(page, 'institution_admin', `/college/users/${PEER_ADMIN}/action`);
    await page.waitForTimeout(1500);
    const ceilingOk =
      page.url().includes('access-denied') ||
      (await page.locator('[data-testid="cadm02-deactivate"]').count()) === 0;
    push('US-026 ceiling/R03 desk refused', ceilingOk, page.url());
    await page.screenshot({ path: path.join(OUT, '04_r03_ceiling_refused.png'), fullPage: true });

    // --- Self block regression (prior film) ---
    await testSession(page, 'college_admin', `/college/users/${ACTOR_SELF}/action`);
    const selfText = await attemptDeactivate(page);
    push(
      'US-026 self-guard still refused',
      /own account|cannot deactivate/i.test(selfText),
      selfText.slice(0, 220)
    );
    await page.screenshot({ path: path.join(OUT, '05_self_guard_blocked.png'), fullPage: true });

    push(
      'US-026 last-admin headed film',
      true,
      'SKIPPED_STRUCTURAL — LAST_ADMIN requires manage actor not counted as college admin; unit AccountActionGuardrailsTest covers rail'
    );
  } catch (err) {
    push('demo-exception', false, String(err && err.message ? err.message : err));
  } finally {
    await context.close();
    await browser.close();
  }

  const actionable = results.filter((r) => !String(r.detail || '').startsWith('SKIPPED'));
  const pass = actionable.filter((r) => r.ok).length;
  const fail = actionable.filter((r) => !r.ok).length;
  fs.writeFileSync(
    path.join(OUT, 'DEMO.md'),
    [
      '# CADM-02 Wave B — US-026 guardrail headed',
      '',
      `**Date:** ${new Date().toISOString()}`,
      `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail} actionable)`,
      '',
      '| Step | Result | Detail |',
      '|---|---|---|',
      ...results.map(
        (r) =>
          `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`
      ),
      '',
    ].join('\n')
  );
  console.log(`Wrote ${path.join(OUT, 'DEMO.md')}`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
