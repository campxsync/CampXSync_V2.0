/**
 * CADM-01 headed read-side demo (S1 + S3).
 * Personas: R04 College Admin, R31 Registrar, R03 Institution Admin, R05 Principal.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-01/evidence');
const BASE = process.env.CAMPX_UI_BASE || 'http://127.0.0.1:3000';
fs.mkdirSync(OUT, { recursive: true });

function loadEnv(rel) {
  const p = path.join(ROOT, rel);
  if (!fs.existsSync(p)) return;
  for (const line of fs.readFileSync(p, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (m && !process.env[m[1]]) process.env[m[1]] = m[2].replace(/^['"]|['"]$/g, '');
  }
}
loadEnv('.env.audit');
loadEnv('frontend/.env.local');

function loadSeed() {
  const p = path.join(ROOT, 'docs/iadm/iadm-02/evidence/.local/seed_accounts.json');
  if (fs.existsSync(p)) return JSON.parse(fs.readFileSync(p, 'utf8'));
  return {};
}
const seed = loadSeed();

const personas = [
  {
    id: 'R04',
    roleName: 'College Admin',
    email: process.env.COLLEGE_ADMIN_EMAIL || '',
    password: process.env.COLLEGE_ADMIN_PW || '',
    expectsHistory: true,
    expectsSelector: false,
  },
  {
    id: 'R31',
    roleName: 'Registrar',
    email: process.env.REGISTRAR_PILOT_EMAIL || '',
    password: process.env.REGISTRAR_PILOT_PW || '',
    expectsHistory: false,
    expectsSelector: false,
  },
  {
    id: 'R03',
    roleName: 'Institution Admin',
    email: process.env.INSTITUTION_ADMIN_EMAIL || seed.r03demo?.email || '',
    password: process.env.INSTITUTION_ADMIN_PW || seed.r03demo?.password || '',
    expectsHistory: false,
    expectsSelector: true,
  },
  {
    id: 'R05',
    roleName: 'Principal',
    email: process.env.PRINCIPAL_EMAIL || seed.r05demo?.email || '',
    password: process.env.PRINCIPAL_PW || seed.r05demo?.password || '',
    expectsHistory: false,
    expectsSelector: false,
    expectsPosture: /Principal — View only/i,
  },
];

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
}

async function login(page, persona) {
  const testRole =
    persona.id === 'R04' ? 'college_admin' :
    persona.id === 'R31' ? 'registrar' :
    persona.id === 'R03' ? 'institution_admin' :
    persona.id === 'R05' ? 'principal' : null;
  if (testRole) {
    await page.goto(`${BASE}/api/auth/test-session?role=${testRole}&returnTo=/college/profile`, {
      waitUntil: 'domcontentloaded',
      timeout: 60000,
    });
    await page.waitForLoadState('networkidle').catch(() => {});
    await page.waitForTimeout(2000);
    return;
  }
  await page.goto(`${BASE}/login`, { waitUntil: 'domcontentloaded', timeout: 60000 });
  await page.fill('input[type="email"], input[name="email"]', persona.email);
  await page.fill('input[type="password"], input[name="password"]', persona.password);
  await page.click('button[type="submit"]');
  await page.waitForTimeout(3000);
}

async function gotoProfile(page) {
  await page.goto(`${BASE}/college/profile`, { waitUntil: 'domcontentloaded', timeout: 60000 });
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(2500);
}

async function setFault(page, faultValue) {
  await page.getByTestId('cadm01-fault-select').selectOption(faultValue);
  await page.waitForTimeout(1200);
}

async function clearFault(page) {
  await setFault(page, '');
}

async function waitForDesk(page) {
  await page.waitForSelector('[data-testid="cadm01-college-desk"]', { timeout: 30000 });
  await page.waitForSelector('[data-testid="cadm01-overview"]', { timeout: 30000 });
}

async function saveShot(page, name) {
  const file = path.join(OUT, name);
  await page.screenshot({ path: file, fullPage: true });
  return file;
}

async function directBlockedWrite(page, persona) {
  return await page.evaluate(async () => {
    const res = await fetch('/api/college/profile', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ expectedVersion: 1, currentVersion: 1, item: 'demo' }),
    });
    const body = await res.json().catch(() => ({}));
    return { status: res.status, body };
  });
}

async function runPersona(browser, persona) {
  const stepPrefix = `${persona.id} ${persona.roleName}`;
  if (!persona.email || !persona.password) {
    push(`${stepPrefix} credentials`, false, 'Missing existing credentials');
    return;
  }

  const context = await browser.newContext({
    recordVideo: { dir: OUT, size: { width: 1280, height: 720 } },
  });
  const page = await context.newPage();

  try {
    await login(page, persona);
    await gotoProfile(page);
    await waitForDesk(page);

    push(`${stepPrefix} US-010 active college context`, await page.getByTestId('cadm01-college-name').count() > 0,
      await saveShot(page, `${persona.id}_us010_context.png`));

    const posture = await page.getByTestId('cadm01-role-posture').textContent().catch(() => '');
    const postureOk = persona.expectsPosture
      ? persona.expectsPosture.test(String(posture || ''))
      : !!posture && /View only|Can manage delegated items/i.test(posture);
    push(`${stepPrefix} US-010 role posture`, postureOk, String(posture || '').trim());

    const selectorCount = await page.getByTestId('cadm01-college-selector').count();
    push(`${stepPrefix} US-011 selector visibility`,
      persona.expectsSelector ? selectorCount > 0 : selectorCount === 0,
      persona.expectsSelector ? 'expected for R03 only' : 'hidden for bound roles');

    if (persona.expectsSelector && selectorCount > 0) {
      const options = await page.locator('[data-testid="cadm01-college-select"] option').allTextContents();
      push(`${stepPrefix} US-011 own-institute selector list`, options.length > 1, options.join(' | '));
      await page.getByTestId('cadm01-college-select').selectOption({ index: 1 });
      await page.waitForTimeout(1500);
      push(`${stepPrefix} US-011 stays view only`,
        /View only/i.test(await page.getByTestId('cadm01-role-posture').textContent().catch(() => '')),
        await saveShot(page, `${persona.id}_us011_selector.png`));
    }

    push(`${stepPrefix} US-012 overview`, await page.getByTestId('cadm01-overview').count() > 0, '');
    push(`${stepPrefix} US-013 profile read mode`, await page.getByTestId('cadm01-profile-readonly-reason').count() > 0, '');
    push(`${stepPrefix} US-014 effective configuration`, await page.getByTestId('cadm01-effective-config').count() > 0, '');

    const firstSetting = page.locator('[data-testid^="cadm01-setting-"]').first();
    if (await firstSetting.count()) {
      await firstSetting.click();
      await page.waitForTimeout(600);
    }
    push(`${stepPrefix} US-015 inspect inherited or locked`, await page.getByTestId('cadm01-setting-detail').count() > 0,
      await saveShot(page, `${persona.id}_us015_setting_detail.png`));

    const detailText = await page.getByTestId('cadm01-setting-detail').textContent().catch(() => '');
    push(`${stepPrefix} US-016 why no edit`, /unavailable|not yet|Contact your institute administrator|No edit/i.test(detailText || ''),
      String(detailText || '').slice(0, 180));

    const editButtons = await page.getByRole('button', { name: /save|approve|publish/i }).count();
    push(`${stepPrefix} US-017 no edit save approve publish controls`,
      editButtons === 0,
      'No save/approve/publish visible');

    const write = await directBlockedWrite(page, persona);
    const blockedShot = await saveShot(page, `${persona.id}_us017_write_refused.png`);
    push(`${stepPrefix} US-017 direct write refused`,
      write.status === 403 && /CONTRACT_PENDING|AUDIT_UNAVAILABLE/i.test(JSON.stringify(write.body)),
      `${blockedShot} status=${write.status}`);

    if (persona.expectsHistory) {
      await gotoProfile(page);
      const histCount = await page.getByTestId('cadm01-history').count();
      const histText = await page.textContent('[data-testid="cadm01-history"]').catch(() => '');
      push(`${stepPrefix} US-025 history visible to R04`, histCount > 0,
        await saveShot(page, `${persona.id}_us025_history.png`));
      push(`${stepPrefix} blocked attempt appears in history`,
        /CADM01_ACTION_BLOCKED|DENIED|BLOCKED/i.test(histText || ''),
        String(histText || '').slice(0, 200));
    } else {
      push(`${stepPrefix} US-027 history hidden from non-R04`,
        await page.getByTestId('cadm01-history').count() === 0,
        await saveShot(page, `${persona.id}_us027_history_hidden.png`));
    }

    await setFault(page, 'service');
    await page.waitForSelector('[data-testid="cadm01-error"]', { timeout: 15000 }).catch(() => {});
    push(`${stepPrefix} US-028 service-failure state`, await page.getByTestId('cadm01-error').count() > 0,
      await saveShot(page, `${persona.id}_us028_service_failure.png`));
    const errorText = await page.getByTestId('cadm01-error').textContent().catch(() => '');
    push(`${stepPrefix} US-030 safe error message`, !!errorText
      && !/Exception|SQLException|stack|jwt|HMAC|signature/i.test(errorText),
      String(errorText || '').trim());

    await setFault(page, 'empty');
    await page.waitForTimeout(1500);
    push(`${stepPrefix} US-028 empty state`, await page.getByTestId('cadm01-config-empty').count() > 0,
      await saveShot(page, `${persona.id}_us028_empty.png`));

    await setFault(page, 'no-access');
    await page.waitForTimeout(1500);
    push(`${stepPrefix} US-028 no-access state`, await page.getByTestId('cadm01-no-access').count() > 0,
      await saveShot(page, `${persona.id}_us028_no_access.png`));

    await clearFault(page);
    await gotoProfile(page);
    await waitForDesk(page);
    push(`${stepPrefix} US-028 loading/no-delegation loaded state`,
      await page.getByTestId('cadm01-no-delegation').count() > 0,
      await saveShot(page, `${persona.id}_us028_no_delegation.png`));
  } catch (e) {
    push(`${stepPrefix} headed run`, false, String(e.message || e));
    try {
      await saveShot(page, `${persona.id}_fatal.png`);
    } catch {}
  } finally {
    await context.close();
  }
}

(async () => {
  const only = (process.env.CADM01_PERSONA || '').trim().toUpperCase();
  const selected = only ? personas.filter((p) => p.id === only) : personas;
  if (!selected.length) {
    console.error('No personas selected. CADM01_PERSONA=', only || '(all)');
    process.exit(2);
  }
  const browser = await chromium.launch({ headless: false });
  for (const persona of selected) {
    await runPersona(browser, persona);
  }
  await browser.close();

  const demoPath = path.join(OUT, 'DEMO.md');
  const newRows = results.map(
    (r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail).replace(/\|/g, '/')} |`
  );
  if (only && fs.existsSync(demoPath)) {
    // Persona-scoped runs keep other roles' prior evidence rows.
    const prev = fs.readFileSync(demoPath, 'utf8').split(/\r?\n/);
    const headerEnd = prev.findIndex((l) => l.startsWith('|---'));
    const kept = prev.filter((l, i) => i <= headerEnd || (l.startsWith('| ') && !l.includes(`| ${only} `)));
    const base = kept.length > headerEnd + 1 ? kept : [
      '# CADM-01 headed read-side demo',
      '',
      `Base: ${BASE}`,
      '',
      '| Step | Result | Detail |',
      '|---|---|---|',
    ];
    while (base.length && base[base.length - 1] === '') base.pop();
    fs.writeFileSync(demoPath, [...base, ...newRows, ''].join('\n'));
  } else {
    const lines = [
      '# CADM-01 headed read-side demo',
      '',
      `Base: ${BASE}`,
      '',
      '| Step | Result | Detail |',
      '|---|---|---|',
      ...newRows,
      '',
    ];
    fs.writeFileSync(demoPath, lines.join('\n'));
  }
  console.log('Wrote', demoPath);
  process.exit(results.some((r) => !r.ok) ? 1 : 0);
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
