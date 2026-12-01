/**
 * CADM-02-US-029 headed demo — stale version conflict on edit.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us029');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const PROFILE_ID = '2e897b80-b275-48c6-9061-0ba86ea7d154';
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
  await page.waitForTimeout(1000);
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 150 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  const stamp = Date.now();
  try {
    await testSession(page, 'college_admin', `/college/users/${PROFILE_ID}`);
    await page.waitForSelector('[data-testid="cadm02-edit-form"]', { timeout: 30000 });
    const nameBefore = await page.inputValue('[data-testid="cadm02-edit-fullname"]');

    // Bump version via a successful save first.
    await page.fill('[data-testid="cadm02-edit-fullname"]', `${nameBefore} ${stamp}`);
    await page.click('[data-testid="cadm02-edit-submit"]');
    await page.waitForSelector('[data-testid="cadm01-s06-saved"]', { timeout: 45000 });
    await page.locator('[data-testid="cadm01-s06-dismiss"]').click();
    await page.waitForTimeout(400);

    // Force stale expectedVersion in the client, then save again.
    await page.evaluate(() => {
      const reactFiberKey = Object.keys(document.querySelector('[data-testid="cadm02-edit-form"]') || {}).find((k) =>
        k.startsWith('__reactFiber')
      );
      void reactFiberKey;
    });
    // Patch through API with wrong version from page context cookies.
    const conflict = await page.evaluate(async ({ profileId }) => {
      const res = await fetch(`/api/college/users?userId=${encodeURIComponent(profileId)}`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          fullName: 'Should Not Win',
          username: 'stale.conflict',
          expectedVersion: 1,
          idempotencyRef: crypto.randomUUID(),
        }),
      });
      const body = await res.json().catch(() => ({}));
      return { status: res.status, body };
    }, { profileId: PROFILE_ID });

    push('API stale version returns conflict', conflict.status === 409 || conflict.body?.errorCode === 'CADM02_VERSION_CONFLICT',
      JSON.stringify({ status: conflict.status, code: conflict.body?.errorCode }).slice(0, 120));

    // Drive UI conflict by injecting stale version into form submission path:
    await page.fill('[data-testid="cadm02-edit-fullname"]', `UI Conflict ${stamp}`);
    await page.evaluate(() => {
      // Hook fetch once to rewrite expectedVersion to 1.
      const original = window.fetch.bind(window);
      window.fetch = async (input, init) => {
        if (typeof input === 'string' && input.includes('/api/college/users') && init && init.method === 'PATCH') {
          const parsed = JSON.parse(String(init.body || '{}'));
          parsed.expectedVersion = 1;
          init = { ...init, body: JSON.stringify(parsed) };
          window.fetch = original;
        }
        return original(input, init);
      };
    });
    await page.click('[data-testid="cadm02-edit-submit"]');
    await page.waitForSelector('[data-testid="cadm01-s06-conflict"]', { timeout: 30000 });
    const kept = await page.inputValue('[data-testid="cadm02-edit-fullname"]');
    push('UI conflict panel shown', true);
    push('Typed input preserved on conflict', kept.includes(`UI Conflict ${stamp}`), kept);
    const reload = await page.locator('[data-testid="cadm01-s06-reload"]').count();
    push('Reload control available', reload === 1);
    await page.screenshot({ path: path.join(OUT, '01_version_conflict.png'), fullPage: true });
  } catch (err) {
    push('demo-exception', false, String(err && err.message ? err.message : err));
  } finally {
    await context.close();
    await browser.close();
  }

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), [
    '# CADM-02-US-029 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
  ].join('\n'));
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US029_VERSION_CONFLICT.md'), [
    '# CADM-02-US-029 — Version conflict on edit',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    `**Done level:** partially completed (headed ${fail === 0 ? 'PASS' : 'FAIL'}; Stitch deferred)`,
    '',
    '- Conflict panel + reload; typed input preserved; no silent overwrite.',
    `- Headed: docs/cadm/cadm-02/evidence/us029/DEMO.md`,
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
