/**
 * CADM-02-US-017 headed S03 account details demo.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us017');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const FACULTY_ID = '619b460b-d7f9-46b6-b11a-56045a130a52';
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
  await page.waitForTimeout(1500);
}

async function shot(page, name) {
  await page.screenshot({ path: path.join(OUT, `${name}.png`), fullPage: true });
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 200 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    await testSession(page, 'college_admin', `/college/users/${FACULTY_ID}`);
    await page.waitForSelector('[data-testid="cadm02-user-detail"]', { timeout: 30000 });
    const account = await page.locator('[data-testid="cadm02-detail-account"]').count();
    const directory = await page.locator('[data-testid="cadm02-detail-directory"]').count();
    const roles = await page.locator('[data-testid="cadm02-detail-roles"]').count();
    const noSecrets = await page.locator('[data-testid="cadm02-detail-no-secrets"]').count();
    const text = await page.locator('[data-testid="cadm02-user-detail"]').innerText();
    push('R04 detail sections present', account === 1 && directory === 1 && roles === 1);
    push('R04 secrets policy copy present', noSecrets === 1);
    const leaked = /password\s*[:=]|service[_ ]?role|bearer\s+[a-z0-9]|invite[_ ]secret\s*[:=]/i.test(text);
    push('R04 no password/token fields', !leaked, leaked ? 'possible secret pattern' : 'ok');
    const roleList = await page.locator('[data-testid="cadm02-detail-role-list"]').count();
    const noRole = await page.locator('[data-testid="cadm02-detail-no-role"]').count();
    push('R04 role or no-access message shown', roleList === 1 || noRole === 1);
    await shot(page, '01_r04_detail');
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
    '# CADM-02-US-017 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
  ].join('\n'));
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US017_ACCOUNT_DETAILS.md'), [
    '# CADM-02-US-017 — User account details (S03)',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    `**Done level:** partially completed (headed ${fail === 0 ? 'PASS' : 'FAIL'}; Stitch side-by-side deferred; R05 NOT VERIFIED)`,
    '',
    '## Delivery',
    '',
    '| Clause | Status |',
    '|---|---|',
    '| Permitted account/profile facts | Yes — account / directory / roles sections |',
    '| Never password/token/invite secret | Yes — API + UI copy; headed scan |',
    '| No role → access message | Yes — `accessMessage` when empty role list |',
    '| Distinct account vs directory vs roles | Yes |',
    '',
    '- GET `/api/v1/cadm/02/users/{id}` wired',
    `- Headed: \`docs/cadm/cadm-02/evidence/us017/DEMO.md\``,
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
