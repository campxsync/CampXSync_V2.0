/**
 * CADM-03-US-009 — Capture side-by-side images (Stitch design vs live page)
 * for all 8 CADM-03 screens for owner review. Never marks owner sign-off done.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');

const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/proof_pass/us009');
const STITCH_ROOT = path.join(ROOT, 'docs/design/stitch/cadm-03');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const SUBJECT_SAMPLE = '619b460b-d7f9-46b6-b11a-56045a130a52';
fs.mkdirSync(OUT, { recursive: true });

const SCREENS = [
  {
    key: '01_access_overview',
    title: 'S01 Access Overview',
    stitch: 's01_access_overview/screen.png',
    role: 'college_admin',
    url: '/college/access',
  },
  {
    key: '02_role_catalogue',
    title: 'S02 Role Catalogue',
    stitch: 's02_role_catalogue/screen.png',
    role: 'college_admin',
    url: '/college/access/catalogue',
  },
  {
    key: '03_assignments',
    title: 'S03 Assignments List',
    stitch: 's03_assignments/screen.png',
    role: 'college_admin',
    url: '/college/access/assignments',
  },
  {
    key: '04_new_request',
    title: 'S04 New Request',
    stitch: 's04_new_request/screen.png',
    role: 'college_admin',
    url: '/college/access/request',
  },
  {
    key: '05_approval_queue',
    title: 'S05 Approval Queue (R05 Principal)',
    stitch: 's05_approval_queue/screen.png',
    role: 'principal',
    url: '/college/access/approvals',
  },
  {
    key: '06_delegations',
    title: 'S06 Delegations',
    stitch: 's06_delegations/screen.png',
    role: 'college_admin',
    url: '/college/access/delegations',
  },
  {
    key: '07_effective_access',
    title: 'S07 Effective Access',
    stitch: 's07_effective_access/screen.png',
    role: 'college_admin',
    url: `/college/access/effective?subjectUserId=${SUBJECT_SAMPLE}`,
  },
  {
    key: '08_access_review',
    title: 'S08 Access Review',
    stitch: 's08_access_review/screen.png',
    role: 'college_admin',
    url: '/college/access/review',
  },
];

async function testSession(page, role, returnTo) {
  await page.goto(
    `${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`,
    { waitUntil: 'domcontentloaded', timeout: 90000 }
  );
  await page.waitForTimeout(1800);
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 80 });
  const context = await browser.newContext({ viewport: { width: 1280, height: 800 } });
  const page = await context.newPage();

  const captured = [];

  try {
    for (const s of SCREENS) {
      await testSession(page, s.role, s.url);
      await page.waitForTimeout(800);
      const livePng = path.join(OUT, `live_${s.key}.png`);
      await page.screenshot({ path: livePng, fullPage: true });

      const stitchPng = path.join(STITCH_ROOT, s.stitch);
      const stitchB64 = fs.readFileSync(stitchPng).toString('base64');
      const liveB64 = fs.readFileSync(livePng).toString('base64');

      const compPage = await context.newPage();
      await compPage.setViewportSize({ width: 1600, height: 960 });
      await compPage.setContent(`
        <!doctype html>
        <html>
          <head>
            <meta charset="utf-8" />
            <style>
              body { margin: 0; font-family: system-ui, sans-serif; background: #0f172a; color: #f8fafc; padding: 20px; }
              h1 { font-size: 18px; margin: 0 0 12px 0; }
              .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; align-items: start; }
              .card { background: #1e293b; border-radius: 8px; padding: 12px; }
              .label { font-size: 13px; font-weight: 600; color: #93c5fd; margin-bottom: 8px; }
              img { width: 100%; height: auto; border-radius: 4px; border: 1px solid #334155; display: block; background: #fff; }
            </style>
          </head>
          <body>
            <h1>CADM-03 US-009 Side-by-Side — ${s.title} (${s.url})</h1>
            <div class="grid">
              <div class="card">
                <div class="label">Stitch Design (${s.stitch})</div>
                <img src="data:image/png;base64,${stitchB64}" />
              </div>
              <div class="card">
                <div class="label">Live Page (${s.role} → ${s.url})</div>
                <img src="data:image/png;base64,${liveB64}" />
              </div>
            </div>
          </body>
        </html>
      `);
      await compPage.waitForTimeout(300);
      const sideFile = `side_by_side_${s.key}.png`;
      await compPage.screenshot({ path: path.join(OUT, sideFile), fullPage: true });
      await compPage.close();

      captured.push({ ...s, liveFile: `live_${s.key}.png`, sideFile });
      console.log(`CAPTURED | ${s.title} -> ${sideFile}`);
    }
  } finally {
    await context.close();
    await browser.close();
  }

  const html = [
    '<!doctype html><html><head><meta charset="utf-8"><title>CADM-03 US-009 Side-by-Side Review</title>',
    '<style>body{font-family:system-ui,sans-serif;margin:24px;background:#f8fafc;color:#0f172a}img{max-width:100%;border:1px solid #cbd5e1;border-radius:6px;margin-bottom:28px}</style></head><body>',
    '<h1>CADM-03 US-009 — Stitch Design vs Live Page (8 Screens)</h1>',
    '<p><strong>Owner review pending</strong> — captured for owner sign-off; sign-off NOT marked done.</p>',
    ...captured.map((c) => `<h2>${c.title}</h2><img src="${c.sideFile}" />`),
    '</body></html>',
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'SIDE_BY_SIDE.html'), html);

  const md = [
    '# CADM-03-US-009 Stitch vs Live Side-by-Side Capture',
    '',
    '**Owner sign-off:** PENDING owner review (NOT marked done).',
    '**Index HTML:** `docs/cadm/cadm-03/evidence/proof_pass/us009/SIDE_BY_SIDE.html`',
    '',
    '| Screen | Stitch Design | Live URL | Side-by-Side PNG |',
    '|---|---|---|---|',
    ...captured.map((c) => `| ${c.title} | \`docs/design/stitch/cadm-03/${c.stitch}\` | \`${c.url}\` | \`${c.sideFile}\` |`),
    '',
    `Generated: ${new Date().toISOString()}`,
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
  process.exit(0);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
