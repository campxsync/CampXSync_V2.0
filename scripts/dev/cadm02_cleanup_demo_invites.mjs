/**
 * CADM-02-US-036 — DEMO invite cleanup helper (dry-run by default).
 * Lists @demo.campxsync.test accounts visible to R04 college user list.
 * Destructive Auth deletes require CAMPX_CADM02_CLEANUP_EXECUTE=true (owner only).
 */
import { chromium } from '../../frontend/node_modules/playwright/index.mjs';

const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const execute = process.env.CAMPX_CADM02_CLEANUP_EXECUTE === 'true';

async function main() {
  const browser = await chromium.launch({ headless: true });
  const page = await browser.newPage();
  await page.goto(`${BASE}/api/auth/test-session?role=college_admin&returnTo=/college/users/list`, {
    waitUntil: 'domcontentloaded',
    timeout: 60000,
  });
  await page.waitForTimeout(1200);
  const payload = await page.evaluate(async () => {
    const res = await fetch('/api/college/users?view=list', { cache: 'no-store' });
    return { status: res.status, body: await res.json().catch(() => ({})) };
  });
  await browser.close();

  const items = Array.isArray(payload.body?.items) ? payload.body.items : [];
  const demo = items.filter((r) => /@demo\.campxsync\.test$/i.test(String(r.email || '')));
  console.log(`List status=${payload.status}; total=${items.length}; demoDomain=${demo.length}`);
  for (const row of demo) {
    console.log(`- ${row.id} ${row.email} ${row.status || ''}`);
  }
  if (!execute) {
    console.log('Dry-run only. Set CAMPX_CADM02_CLEANUP_EXECUTE=true after owner approval to enable deletes (not implemented in this script — report-only).');
    process.exit(0);
  }
  console.error('Execute mode reserved — Auth hard-delete not implemented without a verified admin delete contract.');
  process.exit(2);
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
