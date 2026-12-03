/**
 * CADM-03-US-009 — Capture side-by-side images (Stitch design vs live page) at 1440x900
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
    stitchHtml: 's01_access_overview/code.html',
    stitchPng: 's01_access_overview/screen.png',
    role: 'college_admin',
    url: '/college/access',
    dataNote: 'Data differs: Stitch shows sample counts (14/6/342) and mock activity rows; Live shows real DEV counts & college allowlist/permission keys.',
    remainingDiffs: 'Live uses global app font (Outfit) and includes horizontal CADM-03 tab strip + College Scope context; real DEV counts/UUIDs differ from Stitch mock data.',
  },
  {
    key: '02_role_catalogue',
    title: 'S02 Role Catalogue',
    stitchHtml: 's02_role_catalogue/code.html',
    stitchPng: 's02_role_catalogue/screen.png',
    role: 'college_admin',
    url: '/college/access/catalogue',
    dataNote: 'Data differs: Stitch shows 248 mock roles; Live shows the 9 governed Release 1 allowlist roles.',
    remainingDiffs: 'Live uses global app font (Outfit) and omits unbuilt Export Schema / pagination controls; real DEV role list (9 rows) differs from Stitch mock (248).',
  },
  {
    key: '03_assignments',
    title: 'S03 Assignments List',
    stitchHtml: 's03_assignments/code.html',
    stitchPng: 's03_assignments/screen.png',
    role: 'college_admin',
    url: '/college/access/assignments',
    dataNote: 'Data differs: Stitch shows mock names/emails; Live shows real DEV assignment UUIDs and statuses.',
    remainingDiffs: 'Live displays subject UUIDs (no PII lookup) and omits unbuilt Export CSV button; global font (Outfit) and horizontal sub-nav differ from Stitch sidebar.',
  },
  {
    key: '04_new_request',
    title: 'S04 New Request',
    stitchHtml: 's04_new_request/code.html',
    stitchPng: 's04_new_request/screen.png',
    role: 'college_admin',
    url: '/college/access/request',
    dataNote: 'Data differs: Stitch shows pre-filled mock form; Live shows interactive form with optional Valid from/Valid to (US-033).',
    remainingDiffs: 'Live includes optional Valid from / Valid to date inputs (US-033) and UUID subject input instead of LDAP directory picker.',
  },
  {
    key: '05_approval_queue',
    title: 'S05 Approval Queue (R05 Principal)',
    stitchHtml: 's05_approval_queue/code.html',
    stitchPng: 's05_approval_queue/screen.png',
    role: 'principal',
    url: '/college/access/approvals',
    dataNote: 'Data differs: Stitch shows 3 mock pending items; Live shows real DEV AWAITING_APPROVAL queue (empty if none pending).',
    remainingDiffs: 'Live shows inline rejection-reason input per row (US-026) instead of modal, and omits unbuilt Batch Review / Toggle Empty State controls.',
  },
  {
    key: '06_delegations',
    title: 'S06 Delegations',
    stitchHtml: 's06_delegations/code.html',
    stitchPng: 's06_delegations/screen.png',
    role: 'college_admin',
    url: '/college/access/delegations',
    dataNote: 'Data differs: Stitch shows 3 mock delegations; Live shows real DEV cadm03.delegations rows.',
    remainingDiffs: 'Live uses UUID inputs for Registrar/role subset and omits Stitch persona-preview toggle buttons; real DEV rows differ from mock.',
  },
  {
    key: '07_effective_access',
    title: 'S07 Effective Access',
    stitchHtml: 's07_effective_access/code.html',
    stitchPng: 's07_effective_access/screen.png',
    role: 'college_admin',
    url: `/college/access/effective?subjectUserId=${SUBJECT_SAMPLE}`,
    dataNote: 'Data differs: Stitch shows mock Dr. Evelyn Vance grants; Live shows real DEV evaluated grants for sample subject UUID.',
    remainingDiffs: 'Live uses UUID subject input bar instead of persona dropdown and omits unbuilt Directory Metadata card.',
  },
  {
    key: '08_access_review',
    title: 'S08 Access Review',
    stitchHtml: 's08_access_review/code.html',
    stitchPng: 's08_access_review/screen.png',
    role: 'college_admin',
    url: '/college/access/review',
    dataNote: 'Data differs: Stitch shows 1,428 mock grants; Live shows real DEV college assignments with Expired validity status.',
    remainingDiffs: 'Live omits unbuilt Export report / Batch actions / pagination controls and displays subject UUIDs.',
  },
];

async function testSession(page, role, returnTo) {
  await page.goto(
    `${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`,
    { waitUntil: 'domcontentloaded', timeout: 90000 }
  );
  // Wait for any "Loading..." text in main to settle
  await page.waitForFunction(() => {
    const main = document.querySelector('main') || document.body;
    return !/Loading…|Loading\.\.\./i.test(main.textContent || '');
  }, null, { timeout: 15000 }).catch(() => {});
  await page.waitForTimeout(800);
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 60 });
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  const page = await context.newPage();

  const captured = [];

  try {
    for (const s of SCREENS) {
      // 1. Capture Stitch HTML at 1440x900
      const stitchFile = path.join(STITCH_ROOT, s.stitchHtml);
      await page.goto('file:///' + stitchFile.replace(/\\/g, '/'), { waitUntil: 'load', timeout: 30000 });
      await page.waitForTimeout(500);
      const stitchCapPng = path.join(OUT, `stitch_${s.key}.png`);
      await page.screenshot({ path: stitchCapPng, fullPage: true });

      // 2. Capture Live page at 1440x900
      await testSession(page, s.role, s.url);
      const livePng = path.join(OUT, `live_${s.key}.png`);
      await page.screenshot({ path: livePng, fullPage: true });

      const stitchB64 = fs.readFileSync(stitchCapPng).toString('base64');
      const liveB64 = fs.readFileSync(livePng).toString('base64');

      const compPage = await context.newPage();
      await compPage.setViewportSize({ width: 1600, height: 980 });
      await compPage.setContent(`
        <!doctype html>
        <html>
          <head>
            <meta charset="utf-8" />
            <style>
              body { margin: 0; font-family: system-ui, sans-serif; background: #0f172a; color: #f8fafc; padding: 20px; }
              h1 { font-size: 18px; margin: 0 0 6px 0; }
              .note { font-size: 12px; color: #fde68a; background: #1e293b; border-left: 3px solid #f59e0b; padding: 6px 10px; margin-bottom: 12px; border-radius: 4px; }
              .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; align-items: start; }
              .card { background: #1e293b; border-radius: 8px; padding: 12px; }
              .label { font-size: 13px; font-weight: 600; color: #93c5fd; margin-bottom: 8px; }
              img { width: 100%; height: auto; border-radius: 4px; border: 1px solid #334155; display: block; background: #fff; }
            </style>
          </head>
          <body>
            <h1>CADM-03 US-009 — ${s.title} (1440×900 Stitch vs Live)</h1>
            <div class="note">${s.dataNote}</div>
            <div class="grid">
              <div class="card">
                <div class="label">Stitch Design (${s.stitchHtml} @ 1440×900)</div>
                <img src="data:image/png;base64,${stitchB64}" />
              </div>
              <div class="card">
                <div class="label">Live Page (${s.url} @ 1440×900)</div>
                <img src="data:image/png;base64,${liveB64}" />
              </div>
            </div>
          </body>
        </html>
      `);
      const sideName = `side_by_side_${s.key}.png`;
      await compPage.screenshot({ path: path.join(OUT, sideName), fullPage: true });
      await compPage.close();

      captured.push({ ...s, sideName, stitchCapName: `stitch_${s.key}.png`, liveName: `live_${s.key}.png` });
      console.log(`CAPTURED | ${s.title} -> ${sideName}`);
    }
  } finally {
    await browser.close();
  }

  const htmlIndex = `<!doctype html>
<html>
  <head>
    <meta charset="utf-8" />
    <title>CADM-03 US-009 Stitch vs Live Side-by-Side (1440×900)</title>
    <style>
      body { font-family: system-ui, sans-serif; margin: 24px; background: #f8fafc; color: #0f172a; }
      h1 { margin: 0 0 8px 0; }
      .meta { color: #475569; margin-bottom: 24px; font-size: 14px; }
      .item { background: #fff; border: 1px solid #e2e8f0; border-radius: 10px; padding: 16px; margin-bottom: 24px; }
      .item h2 { margin: 0 0 6px 0; font-size: 16px; }
      .item .data-note { font-size: 12px; color: #92400e; background: #fffbeb; border: 1px solid #fde68a; border-radius: 6px; padding: 6px 10px; margin-bottom: 8px; }
      .item .diff { font-size: 13px; color: #334155; margin: 8px 0 0 0; }
      .item img { width: 100%; border-radius: 6px; border: 1px solid #cbd5e1; margin-top: 8px; }
    </style>
  </head>
  <body>
    <h1>CADM-03 US-009 — Stitch vs Live Side-by-Side (1440×900)</h1>
    <p class="meta">Status: <strong>awaiting owner sign-off</strong> (do not mark verified). Generated: ${new Date().toISOString()}</p>
    ${captured
      .map(
        (c) => `
      <div class="item">
        <h2>${c.title} — <code>${c.url}</code></h2>
        <div class="data-note">${c.dataNote}</div>
        <img src="${c.sideName}" alt="${c.title}" />
        <p class="diff"><strong>Remaining differences:</strong> ${c.remainingDiffs}</p>
      </div>`
      )
      .join('')}
  </body>
</html>`;
  fs.writeFileSync(path.join(OUT, 'SIDE_BY_SIDE.html'), htmlIndex);

  const md = [
    '# CADM-03-US-009 Stitch vs Live Side-by-Side Capture (1440×900)',
    '',
    '**Owner sign-off:** `awaiting owner sign-off` (NOT marked verified).',
    '**Index HTML:** `docs/cadm/cadm-03/evidence/proof_pass/us009/SIDE_BY_SIDE.html`',
    '**Match Report:** `docs/design/stitch/cadm-03/MATCH_REPORT.md`',
    '',
    '| Screen | Stitch Design | Live URL | Side-by-Side PNG | Data Note |',
    '|---|---|---|---|---|',
    ...captured.map((c) => `| ${c.title} | \`docs/design/stitch/cadm-03/${c.stitchHtml}\` | \`${c.url}\` | \`${c.sideName}\` | ${c.dataNote} |`),
    '',
    `Generated: ${new Date().toISOString()}`,
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
}

run().catch((err) => {
  console.error(err);
  process.exit(1);
});
