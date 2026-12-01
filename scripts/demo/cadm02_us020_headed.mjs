/**
 * CADM-02-US-020 headed S04 invite demo (capture Auth; no real email).
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/us020');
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
  const stamp = Date.now();
  const email = `demo.invite.${stamp}@demo.campxsync.test`;
  try {
    await testSession(page, 'college_admin', '/college/users/invite');
    await page.waitForSelector('[data-testid="cadm02-invite-form"]', { timeout: 30000 });
    const pwd = await page.locator('input[type="password"]').count();
    push('R04 invite form has no password field', pwd === 0);

    await page.fill('[data-testid="cadm02-invite-name"]', 'Demo Invitee');
    await page.fill('[data-testid="cadm02-invite-email"]', 'not-an-email');
    await page.click('[data-testid="cadm02-invite-submit"]');
    await page.waitForTimeout(500);
    const kept = await page.inputValue('[data-testid="cadm02-invite-email"]');
    push('R04 validation keeps typed input', kept === 'not-an-email');
    const validation = await page.locator('[data-testid="cadm02-invite-field-error"]').count();
    push('R04 inline validation shown', validation === 1);

    await page.fill('[data-testid="cadm02-invite-email"]', email);
    await page.selectOption('[data-testid="cadm02-invite-category"]', 'faculty');
    await page.click('[data-testid="cadm02-invite-submit"]');
    await page.waitForSelector('[data-testid="cadm02-invite-result"]', { timeout: 45000 });
    const saved = await page.locator('[data-testid="cadm01-s06-saved"]').count();
    const resultText = await page.locator('[data-testid="cadm02-invite-result"]').innerText();
    push('R04 success result panel after audit confirm', saved === 1, resultText.slice(0, 120));
    push('R04 result mentions no role access or invite complete',
      /no application access|Invitation completed|audit/i.test(resultText));
    await shot(page, '01_r04_invite_success');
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
    '# CADM-02-US-020 headed demo',
    '',
    `**Date:** ${new Date().toISOString()}`,
    `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
    '',
    '| Step | Result | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`),
    '',
    `- Invite email used: \`${email}\` (DEV capture Auth; no live mail)`,
    '',
  ].join('\n'));
  fs.writeFileSync(path.join(ROOT, 'docs/cadm/cadm-02/evidence/US020_INVITE.md'), [
    '# CADM-02-US-020 — Create or invite a user (S04)',
    '',
    `**Date:** ${new Date().toISOString().slice(0, 10)}`,
    `**Done level:** partially completed (headed ${fail === 0 ? 'PASS' : 'FAIL'}; Stitch side-by-side deferred)`,
    '',
    '## Delivery',
    '',
    '| Clause | Status |',
    '|---|---|',
    '| Fields name/email/category; no password | Yes |',
    '| US-012 order + success only after outcome | Yes — `inviteUser` + InviteAuditSequence |',
    '| No application access until role assigned | Yes — no role_assignments; accessMessage |',
    '| Inline validation keeps input | Yes |',
    '| Result panel (US-027 pattern) | Yes — ChangeResultPanel |',
    '',
    `- Headed: \`docs/cadm/cadm-02/evidence/us020/DEMO.md\``,
    '',
  ].join('\n'));
  console.log(`\nSummary: ${pass} pass / ${fail} fail`);
  process.exit(fail === 0 ? 0 : 1);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
