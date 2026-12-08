/**
 * CADM-02 Wave C — US-026 last-administrator headed film.
 * Preconditions: peer College Admin profile is INACTIVE so countActiveCollegeAdmins==1
 * while peer still carries COLLEGE_ADMIN role (fixture applied out-of-band / by operator).
 * Actor: college_admin test session (campxsync) attempts deactivate on peer → LAST_ADMIN.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');

const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/wave_c/us026');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const PEER_ADMIN =
  process.env.CAMPX_US026_PEER_ADMIN_ID || 'ba77b8f7-ab32-46bd-85d2-5aade3526880';
const ACTOR_SELF = process.env.CAMPX_US026_SELF_ID || '70a8ffae-b5ad-4c61-a401-16f220893df4';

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

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 160 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    push(
      'Fixture note',
      true,
      `Peer ${PEER_ADMIN} must be INACTIVE with COLLEGE_ADMIN role; actor ${ACTOR_SELF} ACTIVE (count ACTIVE admins = 1)`
    );

    await testSession(page, 'college_admin', `/college/users/${PEER_ADMIN}/action`);
    await page.waitForSelector('[data-testid="cadm02-deactivate"]', { timeout: 30000 });
    await page.screenshot({ path: path.join(OUT, '01_last_admin_before_action.png'), fullPage: true });
    await page.click('[data-testid="cadm02-deactivate"]');
    await page.waitForSelector('[data-testid="cadm02-action-result"]', { timeout: 45000 });
    const text = await page.locator('[data-testid="cadm02-action-result"]').innerText();
    const lastAdmin =
      /last remaining|CADM02_GUARD_LAST_ADMIN/i.test(text) ||
      /cannot act on the last remaining/i.test(text);
    push('US-026 last-admin refused on screen', lastAdmin, text.slice(0, 240));
    await page.screenshot({ path: path.join(OUT, '02_last_admin_blocked.png'), fullPage: true });

    // Peer should remain INACTIVE (fixture) — action must not claim success
    push(
      'US-026 last-admin action not successful',
      /Blocked by authority/i.test(text) && !/successfully/i.test(text),
      text.slice(0, 120)
    );
  } catch (err) {
    push('demo-exception', false, String(err && err.message ? err.message : err));
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  fs.writeFileSync(
    path.join(OUT, 'DEMO.md'),
    [
      '# CADM-02 Wave C — US-026 last-admin headed',
      '',
      `**Date:** ${new Date().toISOString()}`,
      `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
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
