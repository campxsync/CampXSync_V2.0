/**
 * CADM-02 Wave C — US-026 ceiling-on-target headed film.
 * Target must temporarily carry INSTITUTION_ADMIN in-college (fixture applied out-of-band).
 * Actor college_admin attempts deactivate → CADM02_GUARD_CEILING.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');

const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/wave_c/us026_ceiling');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const TARGET =
  process.env.CAMPX_US026_CEILING_TARGET_ID || '11111111-9e05-0000-0000-000000000001';

fs.mkdirSync(OUT, { recursive: true });
fs.mkdirSync(path.join(OUT, 'video'), { recursive: true });

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok: !!ok, detail: String(detail).slice(0, 400) });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${String(detail).slice(0, 220)}`);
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
    push('Fixture note', true, `Target ${TARGET} must carry active INSTITUTION_ADMIN assignment in college scope`);

    await testSession(page, 'college_admin', `/college/users/${TARGET}/action`);
    await page.waitForSelector('[data-testid="cadm02-deactivate"]', { timeout: 30000 });
    await page.screenshot({ path: path.join(OUT, '01_ceiling_target_before.png'), fullPage: true });
    await page.click('[data-testid="cadm02-deactivate"]');
    await page.waitForSelector('[data-testid="cadm02-action-result"]', { timeout: 45000 });
    const text = await page.locator('[data-testid="cadm02-action-result"]').innerText();
    const ceiling =
      /CADM02_GUARD_CEILING|authority ceiling|at or above the college-admin/i.test(text);
    push('US-026 ceiling-on-target refused on screen', ceiling, text.slice(0, 280));
    await page.screenshot({ path: path.join(OUT, '02_ceiling_target_blocked.png'), fullPage: true });
    push(
      'US-026 ceiling action not successful',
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
      '# CADM-02 Wave C — US-026 ceiling-on-target headed',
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

run();
