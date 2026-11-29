/**
 * CADM-01 S1 headed demo — College Profile & Configuration (read-only).
 * Personas: R04 College Admin, R31 Registrar, R03 Institution Admin (seed if present).
 * R05 Principal: skipped unless PRINCIPAL_EMAIL/PW present AND Auth user exists.
 *
 * Usage: node scripts/demo/cadm01_s1_headed.mjs
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-01/evidence/s1');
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
  const candidates = [
    path.join(ROOT, 'docs/iadm/iadm-02/evidence/.local/seed_accounts.json'),
  ];
  for (const p of candidates) {
    if (fs.existsSync(p)) return JSON.parse(fs.readFileSync(p, 'utf8'));
  }
  return {};
}
const seed = loadSeed();

const personas = [
  {
    id: 'R04',
    label: 'College Admin',
    email: process.env.COLLEGE_ADMIN_EMAIL || 'campxsync@gmail.com',
    password: process.env.COLLEGE_ADMIN_PW || '',
  },
  {
    id: 'R31',
    label: 'Registrar',
    email: process.env.REGISTRAR_PILOT_EMAIL || 'registrar.pilot.campx@gmail.com',
    password: process.env.REGISTRAR_PILOT_PW || '',
  },
  {
    id: 'R03',
    label: 'Institution Admin',
    email: process.env.INSTITUTION_ADMIN_EMAIL || seed.r03demo?.email || '',
    password: process.env.INSTITUTION_ADMIN_PW || seed.r03demo?.password || '',
  },
  {
    id: 'R05',
    label: 'Principal',
    email: process.env.PRINCIPAL_EMAIL || 'principal.demo@campxsync.test',
    password: process.env.PRINCIPAL_PW || '',
  },
];

const results = [];
const push = (step, ok, detail = '') => {
  results.push({ step, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
};

async function login(page, email, password) {
  await page.goto(`${BASE}/login`, { waitUntil: 'domcontentloaded', timeout: 60000 });
  await page.fill('input[type="email"], input[name="email"]', email);
  await page.fill('input[type="password"], input[name="password"]', password);
  await page.click('button[type="submit"]');
  await page.waitForTimeout(2500);
}

async function runPersona(browser, p) {
  if (!p.email || !p.password) {
    push(`${p.id} ${p.label} credentials`, false, 'NOT FOUND in .env.audit / seed — skipped');
    return;
  }
  const context = await browser.newContext({
    recordVideo: { dir: OUT, size: { width: 1280, height: 720 } },
  });
  const page = await context.newPage();
  try {
    await login(page, p.email, p.password);
    await page.goto(`${BASE}/college/profile`, { waitUntil: 'domcontentloaded', timeout: 60000 });
    await page.waitForTimeout(2000);
    const desk = await page.getByTestId('cadm01-college-desk').count();
    const name = await page.getByTestId('cadm01-college-name').count();
    const del = await page.getByTestId('cadm01-delegation-state').count();
    const shot = path.join(OUT, `${p.id}_profile.png`);
    await page.screenshot({ path: shot, fullPage: true });
    push(`${p.id} desk visible`, desk > 0, shot);
    push(`${p.id} college context`, name > 0, '');
    push(`${p.id} unavailable delegation`, del > 0, '');
    if (p.id === 'R03') {
      const sel = await page.getByTestId('cadm01-college-selector').count();
      push(`${p.id} college selector`, sel > 0, 'View only selector');
    } else {
      const sel = await page.getByTestId('cadm01-college-selector').count();
      push(`${p.id} no selector`, sel === 0, '');
    }
    if (p.id === 'R04') {
      const hist = await page.getByTestId('cadm01-history').count();
      push(`${p.id} history visible`, hist > 0, '');
    } else {
      const hist = await page.getByTestId('cadm01-history').count();
      push(`${p.id} history hidden`, hist === 0, 'US-027');
    }
  } catch (e) {
    push(`${p.id} headed run`, false, String(e.message || e));
    try {
      await page.screenshot({ path: path.join(OUT, `${p.id}_fail.png`), fullPage: true });
    } catch {}
  } finally {
    await context.close();
  }
}

(async () => {
  const browser = await chromium.launch({ headless: false });
  for (const p of personas) {
    await runPersona(browser, p);
  }
  await browser.close();
  const md = [
    '# CADM-01 S1 headed demo',
    '',
    `Base: ${BASE}`,
    '',
    '| Step | OK | Detail |',
    '|---|---|---|',
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail).replace(/\|/g, '/')} |`),
    '',
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
  console.log('Wrote', path.join(OUT, 'DEMO.md'));
  const failed = results.filter((r) => !r.ok).length;
  process.exit(failed ? 1 : 0);
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
