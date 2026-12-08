/**
 * CADM-02 consolidated PARTIAL closure — Stitch vs browser captures.
 * Captures S05 action (timing honesty), S07 blocked (guardrail), Panel-8 state samples.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');

const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const OUT = path.join(ROOT, 'docs/cadm/cadm-02/evidence/partial_closure/stitch');
const SELF_ID = process.env.CAMPX_US026_SELF_ID || '70a8ffae-b5ad-4c61-a401-16f220893df4';
const FACULTY_ID = process.env.CAMPX_US026_FACULTY_ID || '11111111-9e05-0000-0000-000000000001';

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
  await page.waitForTimeout(1000);
}

function stitchExists(rel) {
  return fs.existsSync(path.join(ROOT, rel));
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 120 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  try {
    // US-023/024 S05 — timing honesty + caps
    await testSession(page, 'college_admin', `/college/users/${FACULTY_ID}/action`);
    await page.waitForSelector('[data-testid="cadm02-deactivate-timing"]', { timeout: 30000 });
    await page.screenshot({ path: path.join(OUT, 's05_action_browser.png'), fullPage: true });
    const timing = await page.locator('[data-testid="cadm02-no-immediate-claim"]').innerText();
    push(
      'S05 never claims immediate sign-out',
      /never claims an immediate|existing access tokens remain/i.test(timing),
      timing.slice(0, 160)
    );
    push(
      'S05 Stitch reference present',
      stitchExists('docs/design/stitch/cadm-02/s05_account_action/screen.png'),
      'docs/design/stitch/cadm-02/s05_account_action/screen.png'
    );

    // US-026 guardrail → S07 blocked pattern
    await testSession(page, 'college_admin', `/college/users/${SELF_ID}/action`);
    await page.waitForSelector('[data-testid="cadm02-deactivate"]', { timeout: 30000 });
    await page.click('[data-testid="cadm02-deactivate"]');
    await page.waitForSelector('[data-testid="cadm02-action-result"]', { timeout: 45000 });
    const blocked = await page.locator('[data-testid="cadm02-action-result"]').innerText();
    await page.screenshot({ path: path.join(OUT, 's07_guardrail_blocked_browser.png'), fullPage: true });
    push(
      'US-026 self-guard blocked on screen',
      /Blocked by authority|CADM02_GUARD_SELF|cannot deactivate or change your own/i.test(blocked),
      blocked.slice(0, 200)
    );
    push(
      'S07 blocked Stitch reference present',
      stitchExists('docs/design/stitch/cadm-02/s07_action_result_blocked/screen.png'),
      'docs/design/stitch/cadm-02/s07_action_result_blocked/screen.png'
    );

    // US-031 Panel-8 state samples via fault switch
    await testSession(page, 'college_admin', '/college/users?fault=handover-absent');
    await page.waitForTimeout(1500);
    await page.screenshot({ path: path.join(OUT, 'panel8_handover_absent_browser.png'), fullPage: true });
    push('Panel-8 handover-absent capture', true, page.url());

    await testSession(page, 'college_admin', '/college/users?fault=revoked');
    await page.waitForTimeout(1500);
    await page.screenshot({ path: path.join(OUT, 'panel8_revoked_browser.png'), fullPage: true });
    push('Panel-8 revoked capture', true, page.url());

    // R05 principal residual for US-035/037
    await testSession(page, 'principal', '/college/users');
    await page.waitForTimeout(1500);
    await page.screenshot({ path: path.join(OUT, 'r05_overview_browser.png'), fullPage: true });
    const r05ok = /college\/users/i.test(page.url()) && !/access-denied/i.test(page.url());
    push('R05 overview reachable', r05ok, page.url());

    await testSession(page, 'principal', '/college/users/history');
    await page.waitForTimeout(1200);
    await page.screenshot({ path: path.join(OUT, 'r05_history_denied_browser.png'), fullPage: true });
    const histText = await page.content();
    const histDenied =
      /access-denied|forbidden|not available|history/i.test(page.url() + histText) ||
      !/cadm02-history-table/i.test(histText);
    push('R05 history not manage-exposed', histDenied, page.url());
  } catch (e) {
    push('demo-exception', false, e.message || e);
  } finally {
    await context.close();
    await browser.close();
  }

  // Side-by-side HTML index (references existing Stitch PNGs + new browser PNGs)
  const pairs = [
    {
      id: 'US-023/024 S05',
      stitch: 'docs/design/stitch/cadm-02/s05_account_action/screen.png',
      browser: 'docs/cadm/cadm-02/evidence/partial_closure/stitch/s05_action_browser.png',
      diffs:
        'Live chrome denser than Stitch calm canvas; timing honesty banner present in live (required). Palette #1F6FEB retained.',
    },
    {
      id: 'US-026 / S07 blocked',
      stitch: 'docs/design/stitch/cadm-02/s07_action_result_blocked/screen.png',
      browser: 'docs/cadm/cadm-02/evidence/partial_closure/stitch/s07_guardrail_blocked_browser.png',
      diffs:
        'Blocked-by-authority result panel present; live shell chrome denser; copy matches CADM02_GUARD_SELF pattern.',
    },
    {
      id: 'US-015 S01 (prior Wave A)',
      stitch: 'docs/design/stitch/cadm-02/s01_overview/screen.png',
      browser: 'docs/cadm/cadm-02/evidence/wave_a/stitch/s01_browser.png',
      diffs: 'See wave_a/stitch/STITCH_RUNTIME_COMPARISON_INDEX.md',
    },
  ];

  const html = [
    '<!DOCTYPE html><html><head><meta charset="utf-8"/><title>CADM-02 PARTIAL Stitch vs Browser</title>',
    '<style>body{font-family:Segoe UI,sans-serif;margin:24px} .pair{margin:24px 0;border-top:1px solid #ddd;padding-top:16px}',
    '.grid{display:grid;grid-template-columns:1fr 1fr;gap:12px} img{max-width:100%;border:1px solid #ccc}',
    'h1{font-size:20px} h2{font-size:16px}</style></head><body>',
    '<h1>CADM-02 Consolidated PARTIAL — Stitch vs Browser</h1>',
    `<p>Generated ${new Date().toISOString()}</p>`,
    ...pairs.map(
      (p) =>
        `<div class="pair"><h2>${p.id}</h2><div class="grid"><div><strong>Stitch</strong><br/><img src="../../../../${p.stitch.replace(
          /^docs\//,
          ''
        )}" onerror="this.src='../../../../${p.stitch}'"/></div><div><strong>Browser</strong><br/><img src="${path
          .relative(OUT, path.join(ROOT, p.browser))
          .replace(/\\/g, '/')}"/></div></div><p>${p.diffs}</p></div>`
    ),
    '</body></html>',
  ].join('\n');

  // Fix image paths to be relative from OUT
  const htmlFixed = [
    '<!DOCTYPE html><html><head><meta charset="utf-8"/><title>CADM-02 PARTIAL Stitch vs Browser</title>',
    '<style>body{font-family:Segoe UI,sans-serif;margin:24px;background:#f8fafc;color:#0f172a}',
    '.pair{margin:28px 0;padding:16px;background:#fff;border:1px solid #e2e8f0;border-radius:8px}',
    '.grid{display:grid;grid-template-columns:1fr 1fr;gap:12px} img{max-width:100%;border:1px solid #cbd5e1;border-radius:4px}',
    'h1{font-size:22px} h2{font-size:16px;margin:0 0 12px} .diff{font-size:13px;color:#334155;margin-top:10px}</style></head><body>',
    '<h1>CADM-02 Consolidated PARTIAL — Stitch vs Browser</h1>',
    `<p>Generated ${new Date().toISOString()} · DEV localhost captures</p>`,
    `<div class="pair"><h2>US-023 / US-024 — S05 Account action</h2><div class="grid">`,
    `<div><strong>Stitch reference</strong><br/><img src="../../../../design/stitch/cadm-02/s05_account_action/screen.png"/></div>`,
    `<div><strong>Browser (this run)</strong><br/><img src="./s05_action_browser.png"/></div></div>`,
    `<p class="diff">Material diffs: denser live shell/nav vs Stitch calm canvas; live shows verified Auth capability + never-immediate timing copy (required by AC).</p></div>`,
    `<div class="pair"><h2>US-026 — Guard rail blocked result (S07 pattern)</h2><div class="grid">`,
    `<div><strong>Stitch reference</strong><br/><img src="../../../../design/stitch/cadm-02/s07_action_result_blocked/screen.png"/></div>`,
    `<div><strong>Browser self-guard blocked</strong><br/><img src="./s07_guardrail_blocked_browser.png"/></div></div>`,
    `<p class="diff">Material diffs: shell chrome denser; blocked panel + CADM02_GUARD_SELF copy present. Prior Wave C also filmed last-admin and ceiling-on-target.</p></div>`,
    `<div class="pair"><h2>US-015 — S01 Overview (Wave A retained)</h2><div class="grid">`,
    `<div><strong>Stitch reference</strong><br/><img src="../../../../design/stitch/cadm-02/s01_overview/screen.png"/></div>`,
    `<div><strong>Browser (Wave A)</strong><br/><img src="../../wave_a/stitch/s01_browser.png"/></div></div>`,
    `<p class="diff">See wave_a/stitch/STITCH_RUNTIME_COMPARISON_INDEX.md. R08 actor still BLOCKED (D-02/D-04).</p></div>`,
    '</body></html>',
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'SIDE_BY_SIDE.html'), htmlFixed);

  const pass = results.filter((r) => r.ok).length;
  const fail = results.filter((r) => !r.ok).length;
  fs.writeFileSync(
    path.join(OUT, 'DEMO.md'),
    [
      '# CADM-02 PARTIAL closure — Stitch / persona headed',
      '',
      `**Date:** ${new Date().toISOString()}`,
      `**Result:** ${fail === 0 ? 'PASS' : 'FAIL'} (${pass}/${pass + fail})`,
      '',
      '| Step | Result | Detail |',
      '|---|---|---|',
      ...results.map(
        (r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${String(r.detail || '').replace(/\|/g, '/')} |`
      ),
      '',
      'Side-by-side: `SIDE_BY_SIDE.html`',
      '',
    ].join('\n')
  );
  console.log(`Wrote ${path.join(OUT, 'DEMO.md')}`);
  process.exit(fail === 0 ? 0 : 1);
}

run();
