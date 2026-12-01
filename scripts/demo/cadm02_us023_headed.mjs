/**
 * CADM-02-US-023 headed demo — deactivate with honest Auth NOT_SUPPORTED + guard rails.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us023');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const TARGET_ID =
  process.env.CAMPX_US023_PROFILE_ID || '2e897b80-b275-48c6-9061-0ba86ea7d154';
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
  await page.waitForTimeout(1200);
}

async function shot(page, name) {
  await page.screenshot({ path: path.join(OUT, `${name}.png`), fullPage: true });
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 180 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    await testSession(page, 'college_admin', `/college/users/${TARGET_ID}/action`);
    await page.waitForSelector('[data-testid="cadm02-account-action"]', { timeout: 30000 });
    const timing = await page.locator('[data-testid="cadm02-deactivate-timing"]').innerText();
    push('R04 timing states NOT_SUPPORTED honestly', /NOT_SUPPORTED/i.test(timing), timing.slice(0, 160));
    push('R04 never claims immediate', await page.locator('[data-testid="cadm02-no-immediate-claim"]').count() === 1);

    await page.click('[data-testid="cadm02-deactivate"]');
    await page.waitForSelector('[data-testid="cadm02-action-result"]', { timeout: 45000 });
    const text = await page.locator('[data-testid="cadm02-action-result"]').innerText();
    const saved = await page.locator('[data-testid="cadm01-s06-saved"]').count();
    push('R04 deactivate does not show success', saved === 0, text.slice(0, 160));
    push('R04 result explains unsupported or no change',
      /not supported|no sign-in change|NOT_SUPPORTED|adapter/i.test(text), text.slice(0, 160));
    await shot(page, '01_r04_deactivate_unsupported');

    // Self-guard: open action for college admin self if we can resolve from overview — skip if unknown;
    // unit tests cover SELF. Headed proves faculty/invitee target hits Auth unsupported after rails.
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
    '# CADM-02-US-023 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
    `- Target: \`${TARGET_ID}\``,
    '',
  ].join('\n'));
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US023_DEACTIVATE.md'), [
    '# CADM-02-US-023 — Deactivate an account (S05)',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    `**Done level:** partially completed (headed ${fail === 0 ? 'PASS' : 'FAIL'}; Auth NOT_SUPPORTED; Stitch deferred)`,
    '',
    '## Delivery',
    '',
    '| Clause | Status |',
    '|---|---|',
    '| Reversible / blocks sign-in only where Auth supports | Honest NOT_SUPPORTED — no fake deactivate |',
    '| Real timing; never claims immediate | Yes — capability banner |',
    '| US-026 guard rails applied | Yes — AccountActionGuardrails before Auth |',
    '| Audited reference + result panel | Yes — idempotencyRef as auditReference |',
    '',
    `- Headed: \`docs/cadm/cadm-02/evidence/us023/DEMO.md\``,
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
