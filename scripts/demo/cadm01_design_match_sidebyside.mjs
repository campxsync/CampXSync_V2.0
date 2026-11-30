/**
 * Build side-by-side Stitch design vs live CADM-01 page screenshots.
 * Requires stack up. Uses Playwright + sharp if available; otherwise copies design PNG only.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';
import { spawnSync } from 'child_process';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-01/evidence/design-match');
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

const pairs = [
  {
    id: 'S01',
    design: path.join(ROOT, 'docs/design/stitch/cadm-01/s01_overview/screen.png'),
    out: path.join(OUT, 'S01_overview_side_by_side.png'),
    anchor: '[data-testid="cadm01-overview"]',
  },
  {
    id: 'S02',
    design: path.join(ROOT, 'docs/design/stitch/cadm-01/s02_profile/screen.png'),
    out: path.join(OUT, 'S02_profile_side_by_side.png'),
    anchor: '[data-testid="cadm01-profile"]',
  },
  {
    id: 'S03',
    design: path.join(ROOT, 'docs/design/stitch/cadm-01/s03_effective_config/screen.png'),
    out: path.join(OUT, 'S03_effective_config_side_by_side.png'),
    anchor: '[data-testid="cadm01-effective-config"]',
  },
  {
    id: 'S05',
    design: path.join(ROOT, 'docs/design/stitch/cadm-01/s05_history/screen.png'),
    out: path.join(OUT, 'S05_history_side_by_side.png'),
    anchor: '[data-testid="cadm01-history"]',
  },
];

function composeSideBySide(leftPng, rightPng, outPng) {
  // Prefer ImageMagick if present
  const magick = spawnSync('magick', [leftPng, rightPng, '+append', outPng], { encoding: 'utf8' });
  if (magick.status === 0) return true;
  const convert = spawnSync('convert', [leftPng, rightPng, '+append', outPng], { encoding: 'utf8' });
  if (convert.status === 0) return true;
  // Fallback: copy design only and note live shot separately
  fs.copyFileSync(leftPng, outPng.replace('_side_by_side.png', '_design_only.png'));
  fs.copyFileSync(rightPng, outPng.replace('_side_by_side.png', '_live_only.png'));
  // Write a simple HTML composite reference
  const html = `<!doctype html><html><body style="margin:0;display:flex;gap:8px;background:#0f172a">
<img src="${path.basename(leftPng)}" style="max-width:49vw"/><img src="${path.basename(rightPng)}" style="max-width:49vw"/>
</body></html>`;
  fs.writeFileSync(outPng.replace('.png', '.html'), html);
  return false;
}

const browser = await chromium.launch({ headless: true });
const context = await browser.newContext({ viewport: { width: 1440, height: 1100 } });
const page = await context.newPage();
await page.goto(`${BASE}/api/auth/test-session?role=college_admin&returnTo=/college/profile`, {
  waitUntil: 'domcontentloaded',
  timeout: 60000,
});
await page.waitForLoadState('networkidle').catch(() => {});
await page.waitForSelector('[data-testid="cadm01-college-desk"]', { timeout: 45000 });

const notes = [];
for (const pair of pairs) {
  if (!fs.existsSync(pair.design)) {
    notes.push(`${pair.id}: missing design PNG`);
    continue;
  }
  const livePath = path.join(OUT, `${pair.id}_live.png`);
  const el = page.locator(pair.anchor).first();
  if ((await el.count()) === 0) {
    notes.push(`${pair.id}: live anchor missing (${pair.anchor})`);
    continue;
  }
  await el.scrollIntoViewIfNeeded();
  await page.waitForTimeout(400);
  await el.screenshot({ path: livePath });
  const ok = composeSideBySide(pair.design, livePath, pair.out);
  notes.push(`${pair.id}: ${ok ? 'side-by-side written' : 'design+live written (no magick append)'} → ${pair.out}`);
}
await browser.close();
fs.writeFileSync(path.join(OUT, 'SIDE_BY_SIDE_NOTES.md'), ['# Side-by-side capture notes', '', ...notes.map((n) => `- ${n}`), ''].join('\n'));
console.log(notes.join('\n'));
