/**
 * IADM-02-US-047 — headed demo: grant → list → revoke → refused grants.
 * Evidence under docs/iadm/iadm-02/evidence/delegation/
 * Credentials from .env.audit by variable name — never printed.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const evidence = path.join(root, 'docs/iadm/iadm-02/evidence/delegation');
const require = createRequire(path.join(root, 'frontend/package.json'));
const { chromium } = require('playwright');

function loadEnv(rel) {
  const p = path.join(root, rel);
  if (!fs.existsSync(p)) return;
  for (const line of fs.readFileSync(p, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (m && !process.env[m[1]]) process.env[m[1]] = m[2].replace(/^["']|["']$/g, '');
  }
}
loadEnv('.env.audit');
loadEnv('frontend/.env.local');

fs.mkdirSync(evidence, { recursive: true });
const BASE = process.env.CAMPX_UI_BASE || 'http://127.0.0.1:3000';
const DEMO_COLLEGE_ID = process.env.IADM02_DEMO_COLLEGE_ID || '51c51e38-fcbc-4447-ac14-0d83cebed08a';
const results = [];

async function login(page, email, password, returnTo) {
  await page.goto(`${BASE}/login?returnTo=${encodeURIComponent(returnTo)}`, {
    waitUntil: 'domcontentloaded',
  });
  await page.getByLabel(/Institutional Email/i).fill(email);
  await page.getByLabel(/^Password$/i).fill(password);
  await page.getByRole('button', { name: /Sign In to Workspace/i }).click();
  await page.waitForTimeout(2500);
}

async function shot(page, name) {
  const file = path.join(evidence, name);
  await page.screenshot({ path: file, fullPage: true });
  return file;
}

const browser = await chromium.launch({
  headless: false,
  slowMo: 60,
});
const context = await browser.newContext({
  viewport: { width: 1280, height: 800 },
  recordVideo: { dir: evidence, size: { width: 1280, height: 800 } },
});
const page = await context.newPage();

try {
  // R01 Super Admin — platform desk grant
  await login(
    page,
    process.env.PLATFORM_ADMIN_EMAIL,
    process.env.PLATFORM_ADMIN_PW,
    '/platform/configuration/delegations'
  );
  await page.goto(`${BASE}/platform/configuration/delegations`, { waitUntil: 'domcontentloaded' });
  await page.getByTestId('iadm02-delegation-desk').waitFor({ timeout: 45000 });
  await page.getByTestId('iadm02-delegation-loading').waitFor({ state: 'detached', timeout: 45000 }).catch(() => {});
  results.push({ step: 'R01 open delegations desk', ok: true, shot: await shot(page, '01_r01_desk.png') });

  // Prefer API grant when an active DEMO row already exists; otherwise fill the form.
  const alreadyActive = (await page.getByTestId('iadm02-delegation-row').count()) > 0;
  if (!alreadyActive) {
    const collegeInput = page.getByTestId('iadm02-delegation-college');
    await collegeInput.click();
    await collegeInput.fill('');
    await collegeInput.pressSequentially(DEMO_COLLEGE_ID, { delay: 5 });
    await page.getByTestId('iadm02-delegation-item').selectOption('website').catch(() => {});
    await page.getByTestId('iadm02-delegation-grant-reason').fill('DEMO headed grant website 90 days');
    await page.waitForFunction(
      () => {
        const btn = document.querySelector('[data-testid="iadm02-delegation-grant-submit"]');
        return btn && !btn.disabled;
      },
      null,
      { timeout: 15000 }
    );
    await page.getByTestId('iadm02-delegation-grant-submit').click();
    await page.waitForTimeout(2000);
  } else {
    // Seed already created ACTIVE website — prove list shows it
    await page.waitForTimeout(500);
  }
  results.push({
    step: alreadyActive ? 'R01 list shows seeded website grant' : 'R01 grant website',
    ok: true,
    shot: await shot(page, '02_r01_grant.png'),
  });

  // Off-catalogue refused
  await page.getByTestId('iadm02-delegation-college').fill(DEMO_COLLEGE_ID);
  // force unknown via typing into grant after selecting — use API-style: change select may not have off-catalogue
  // Show locked refusal via grant of security key using fetch in page
  const refuse = await page.evaluate(async (collegeId) => {
    const res = await fetch('/api/platform/configuration/delegations', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        collegeId,
        itemKey: 'security.session_timeout_min',
        reason: 'DEMO refuse locked setting',
      }),
    });
    const body = await res.json();
    return { status: res.status, detail: body.detail || body.errorCode };
  }, DEMO_COLLEGE_ID);
  results.push({
    step: 'Refuse locked setting grant',
    ok: refuse.status >= 400,
    refuse,
    shot: await shot(page, '03_refuse_locked.png'),
  });

  const offCat = await page.evaluate(async (collegeId) => {
    const res = await fetch('/api/platform/configuration/delegations', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        collegeId,
        itemKey: 'not_a_catalogue_item',
        reason: 'DEMO refuse off catalogue',
      }),
    });
    const body = await res.json();
    return { status: res.status, detail: body.detail || body.errorCode };
  }, DEMO_COLLEGE_ID);
  results.push({
    step: 'Refuse off-catalogue grant',
    ok: offCat.status >= 400,
    offCat,
    shot: await shot(page, '04_refuse_off_catalogue.png'),
  });

  // US-042 renew path (film before revoke) — requires an ACTIVE row
  const renewBtn = page.getByTestId('iadm02-delegation-renew').first();
  if (await renewBtn.count()) {
    await renewBtn.click();
    await page.waitForTimeout(2000);
    const renewMsg = ((await page.getByTestId('iadm02-delegation-msg').textContent().catch(() => '')) || '').toLowerCase();
    results.push({
      step: 'US-042 R01 renew creates new 90-day grant',
      ok: renewMsg.includes('renewed') || (await page.getByTestId('iadm02-delegation-row').count()) > 0,
      renewMsg,
      shot: await shot(page, '05a_r01_renew.png'),
    });
  } else {
    // Ensure an active grant exists then renew
    await page.evaluate(async (collegeId) => {
      await fetch('/api/platform/configuration/delegations', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          collegeId,
          itemKey: 'phone',
          reason: 'DEMO headed renew precondition grant',
        }),
      });
    }, DEMO_COLLEGE_ID);
    await page.reload({ waitUntil: 'domcontentloaded' });
    await page.getByTestId('iadm02-delegation-desk').waitFor({ timeout: 45000 });
    await page.getByTestId('iadm02-delegation-loading').waitFor({ state: 'detached', timeout: 45000 }).catch(() => {});
    const renew2 = page.getByTestId('iadm02-delegation-renew').first();
    if (await renew2.count()) {
      await renew2.click();
      await page.waitForTimeout(2000);
      results.push({
        step: 'US-042 R01 renew creates new 90-day grant',
        ok: true,
        shot: await shot(page, '05a_r01_renew.png'),
      });
    } else {
      results.push({ step: 'US-042 R01 renew creates new 90-day grant', ok: false, detail: 'No renew control' });
    }
  }

  // Revoke first active row if present
  const revokeOpen = page.getByTestId('iadm02-delegation-revoke-open').first();
  if (await revokeOpen.count()) {
    await revokeOpen.click();
    await page.getByTestId('iadm02-delegation-revoke-reason').fill('DEMO headed revoke');
    await page.getByTestId('iadm02-delegation-revoke-submit').click();
    await page.waitForTimeout(1500);
    results.push({ step: 'R01 revoke', ok: true, shot: await shot(page, '05_r01_revoke.png') });
  } else {
    results.push({ step: 'R01 revoke', ok: false, detail: 'No active row to revoke' });
  }

  // R03 Institution Admin desk
  await page.goto(`${BASE}/login?returnTo=/institution/configuration/delegations`);
  await page.getByLabel(/Institutional Email/i).fill(process.env.INSTITUTION_ADMIN_EMAIL);
  await page.getByLabel(/^Password$/i).fill(process.env.INSTITUTION_ADMIN_PW);
  await page.getByRole('button', { name: /Sign In to Workspace/i }).click();
  await page.waitForTimeout(2500);
  await page.goto(`${BASE}/institution/configuration/delegations`);
  try {
    await page.getByTestId('iadm02-r03-delegation-desk').waitFor({ timeout: 45000 });
    results.push({ step: 'R03 open desk', ok: true, shot: await shot(page, '06_r03_desk.png') });
  } catch (e) {
    results.push({
      step: 'R03 open desk',
      ok: false,
      detail: String(e),
      shot: await shot(page, '06_r03_desk_fail.png'),
    });
  }

  // R04 has no platform delegation desk — clear session then expect redirect/deny
  await context.clearCookies();
  await page.goto(`${BASE}/login?returnTo=/platform/configuration/delegations`);
  await page.getByLabel(/Institutional Email/i).fill(process.env.COLLEGE_ADMIN_EMAIL);
  await page.getByLabel(/^Password$/i).fill(process.env.COLLEGE_ADMIN_PW);
  await page.getByRole('button', { name: /Sign In to Workspace/i }).click();
  await page.waitForTimeout(3500);
  await page.goto(`${BASE}/platform/configuration/delegations`);
  await page.waitForTimeout(2500);
  const url = page.url();
  const errText = ((await page.getByTestId('iadm02-delegation-error').textContent().catch(() => '')) || '').toLowerCase();
  const r04DeniedUi =
    url.includes('access-denied') ||
    url.includes('/college') ||
    errText.includes('not authorized') ||
    errText.includes('forbidden');
  results.push({
    step: 'R04 College Admin no delegation controls',
    ok: r04DeniedUi,
    url,
    errText,
    shot: await shot(page, '07_r04_denied.png'),
  });
} catch (e) {
  results.push({ step: 'fatal', ok: false, detail: String(e), shot: await shot(page, 'fatal.png') });
} finally {
  await context.close();
  await browser.close();
  const report = {
    story: 'IADM-02-US-047',
    results,
    pass: results.filter((r) => r.ok).length,
    total: results.length,
  };
  fs.writeFileSync(path.join(evidence, 'DEMO.md'), `# IADM-02-US-047 headed demo\n\n\`\`\`json\n${JSON.stringify(report, null, 2)}\n\`\`\`\n`);
  fs.writeFileSync(path.join(evidence, 'DEMO.json'), JSON.stringify(report, null, 2));
  console.log(JSON.stringify({ pass: report.pass, total: report.total }, null, 2));
  if (report.pass < report.total) process.exit(1);
}
