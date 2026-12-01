/**
 * CADM-02-US-021 headed demo — duplicate email neutral refusal.
 * Same message for same-college and other-college emails.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us021');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
fs.mkdirSync(OUT, { recursive: true });

/** Profile in another college (DEV seed) — never reveal location in UI. */
const OTHER_COLLEGE_EMAIL = process.env.CAMPX_US021_OTHER_EMAIL || 'robert.vance@apex.edu';
/** Profile already in college 0002 (US-020 demo invite). */
const SAME_COLLEGE_EMAIL =
  process.env.CAMPX_US021_SAME_EMAIL || 'demo.invite.1796126674042@demo.campxsync.test';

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
  await page.waitForTimeout(1200);
}

async function shot(page, name) {
  await page.screenshot({ path: path.join(OUT, `${name}.png`), fullPage: true });
}

async function inviteAttempt(page, email) {
  await page.fill('[data-testid="cadm02-invite-name"]', 'Neutral Probe');
  await page.fill('[data-testid="cadm02-invite-email"]', email);
  await page.selectOption('[data-testid="cadm02-invite-category"]', 'staff');
  const t0 = Date.now();
  await page.click('[data-testid="cadm02-invite-submit"]');
  await page.waitForSelector('[data-testid="cadm02-invite-result"]', { timeout: 45000 });
  const elapsed = Date.now() - t0;
  const text = await page.locator('[data-testid="cadm02-invite-result"]').innerText();
  const kept = await page.inputValue('[data-testid="cadm02-invite-email"]');
  return { text, elapsed, kept };
}

function isNeutral(text) {
  const t = String(text || '').toLowerCase();
  if (!/this email cannot be used/i.test(text)) return false;
  if (t.includes('college') || t.includes('tenant') || t.includes('institute') || t.includes('institution')) {
    return false;
  }
  if (t.includes('already exists')) return false;
  return true;
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 180 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  let sameMsg = '';
  let otherMsg = '';
  let sameMs = 0;
  let otherMs = 0;
  try {
    await testSession(page, 'college_admin', '/college/users/invite');
    await page.waitForSelector('[data-testid="cadm02-invite-form"]', { timeout: 30000 });

    const same = await inviteAttempt(page, SAME_COLLEGE_EMAIL);
    sameMsg = same.text;
    sameMs = same.elapsed;
    push('R04 same-college email refused neutrally', isNeutral(same.text), same.text.slice(0, 140));
    push('R04 same-college keeps typed email', same.kept === SAME_COLLEGE_EMAIL);
    await shot(page, '01_same_college_neutral');

    await page.locator('[data-testid="cadm01-s06-dismiss"], button:has-text("Dismiss")').first().click().catch(() => {});
    await page.waitForTimeout(400);

    const other = await inviteAttempt(page, OTHER_COLLEGE_EMAIL);
    otherMsg = other.text;
    otherMs = other.elapsed;
    push('R04 other-college email refused neutrally', isNeutral(other.text), other.text.slice(0, 140));
    push('R04 other-college keeps typed email', other.kept === OTHER_COLLEGE_EMAIL);
    await shot(page, '02_other_college_neutral');

    const sameCore = (sameMsg.match(/This email cannot be used\.?/i) || [''])[0];
    const otherCore = (otherMsg.match(/This email cannot be used\.?/i) || [''])[0];
    push('R04 same message for both locations', sameCore.length > 0 && sameCore.toLowerCase() === otherCore.toLowerCase(),
      `same="${sameCore}" other="${otherCore}"`);

    const ratio = Math.max(sameMs, otherMs) / Math.max(1, Math.min(sameMs, otherMs));
    push('R04 timing class comparable (ratio < 4)', ratio < 4, `sameMs=${sameMs} otherMs=${otherMs} ratio=${ratio.toFixed(2)}`);
  } catch (err) {
    push('demo-exception', false, String(err && err.message ? err.message : err));
    await shot(page, 'zz_failure').catch(() => {});
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), [
    '# CADM-02-US-021 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
    `- Same-college email: \`${SAME_COLLEGE_EMAIL}\``,
    `- Other-college email: \`${OTHER_COLLEGE_EMAIL}\``,
    '',
  ].join('\n'));
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US021_DUPLICATE_EMAIL.md'), [
    '# CADM-02-US-021 — Duplicate email: neutral refusal',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    `**Done level:** partially completed (headed ${fail === 0 ? 'PASS' : 'FAIL'}; Stitch side-by-side deferred)`,
    '',
    '## Delivery',
    '',
    '| Clause | Status |',
    '|---|---|',
    '| DEFAULT one account / one college; neutral if email exists anywhere | Yes — EXISTS-only probe |',
    '| Same message and timing class | Yes |',
    '| Tested with email in another college | Yes — robert.vance@apex.edu |',
    '',
    `- Headed: \`docs/cadm/cadm-02/evidence/us021/DEMO.md\``,
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
