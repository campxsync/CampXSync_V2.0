/**
 * CADM-03 live apply → ACTIVE → revoke via BFF + DB read-back markers.
 * Subject: faculty.campx (R39 Faculty Advisor). Actor: college_admin test session.
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const OUT = path.join(ROOT, 'docs/cadm/cadm-03/evidence/live');
const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const SUBJECT = process.env.CADM03_SUBJECT_USER_ID || '619b460b-d7f9-46b6-b11a-56045a130a52';
const ROLE = process.env.CADM03_ROLE_CODE || 'R39';
fs.mkdirSync(OUT, { recursive: true });

const results = [];
function push(step, ok, detail = '') {
  results.push({ step, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${detail}`);
}

async function testSession(page, role, returnTo) {
  await page.goto(
    `${BASE}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=${encodeURIComponent(returnTo)}`,
    { waitUntil: 'domcontentloaded', timeout: 90000 }
  );
  await page.waitOnce?.();
  await page.waitForTimeout(1500);
}

async function shot(page, name) {
  const file = path.join(OUT, `${name}.png`);
  await page.screenshot({ path: file, fullPage: true });
  return file;
}

async function run() {
  const browser = await chromium.launch({ headless: false, slowMo: 120 });
  const context = await browser.newContext({
    recordVideo: { dir: path.join(OUT, 'video'), size: { width: 1280, height: 720 } },
    viewport: { width: 1280, height: 720 },
  });
  const page = await context.newPage();
  let requestId = null;
  let submitBody = null;
  let revokeBody = null;
  try {
    await testSession(page, 'college_admin', '/college/access/request');
    await shot(page, '01_request_form');

    const submit = await page.evaluate(
      async ({ subjectUserId, roleCode }) => {
        const res = await fetch('/api/college/access/requests', {
          method: 'POST',
          credentials: 'include',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            subjectUserId,
            roleCode,
            reason: 'CADM-03 live apply/revoke evidence',
            approvalRequired: false,
            idempotencyKey: `cadm03-live-${Date.now()}`,
          }),
        });
        const body = await res.json().catch(() => ({}));
        return { status: res.status, body };
      },
      { subjectUserId: SUBJECT, roleCode: ROLE }
    );
    submitBody = submit.body;
    requestId = submit.body?.id || null;
    push(
      'submit+auto-apply',
      submit.status >= 200 && submit.status < 300 && !!requestId,
      `http=${submit.status} id=${requestId} status=${submit.body?.status}`
    );
    fs.writeFileSync(path.join(OUT, 'submit.json'), JSON.stringify(submit, null, 2));

    if (requestId) {
      await page.goto(`${BASE}/college/access/assignments/${requestId}`, {
        waitUntil: 'domcontentloaded',
        timeout: 60000,
      });
      await page.waitForTimeout(1500);
      await shot(page, '02_assignment_detail');

      if (String(submit.body?.status) !== 'ACTIVE') {
        const apply = await page.evaluate(async (id) => {
          const res = await fetch(`/api/college/access/requests/${id}/apply`, {
            method: 'POST',
            credentials: 'include',
          });
          return { status: res.status, body: await res.json().catch(() => ({})) };
        }, requestId);
        push('explicit apply', apply.status >= 200 && apply.status < 300, `http=${apply.status} status=${apply.body?.status}`);
        fs.writeFileSync(path.join(OUT, 'apply.json'), JSON.stringify(apply, null, 2));
      } else {
        push('auto ACTIVE', true, 'submit returned ACTIVE');
      }

      const revoke = await page.evaluate(async (id) => {
        const res = await fetch(`/api/college/access/assignments/${id}/revoke`, {
          method: 'POST',
          credentials: 'include',
        });
        return { status: res.status, body: await res.json().catch(() => ({})) };
      }, requestId);
      revokeBody = revoke.body;
      push(
        'revoke',
        revoke.status >= 200 && revoke.status < 300 && String(revoke.body?.status) === 'REVOKED',
        `http=${revoke.status} status=${revoke.body?.status}`
      );
      fs.writeFileSync(path.join(OUT, 'revoke.json'), JSON.stringify(revoke, null, 2));

      await page.goto(`${BASE}/college/access/audit`, { waitUntil: 'domcontentloaded' });
      await page.waitForTimeout(1500);
      await shot(page, '03_college_audit_trail');

      await testSession(page, 'platform_admin', '/institution/operations');
      await page.waitForTimeout(2000);
      await shot(page, '04_iadm08_operations');
    }
  } finally {
    await context.close();
    await browser.close();
  }

  const md = [
    '# CADM-03 live apply → revoke evidence',
    '',
    `- Subject: \`${SUBJECT}\` role \`${ROLE}\``,
    `- Request id: \`${requestId || 'n/a'}\``,
    `- Submit status: \`${submitBody?.status || 'n/a'}\``,
    `- Revoke status: \`${revokeBody?.status || 'n/a'}\``,
    '',
    `| Step | OK | Detail |`,
    `| --- | --- | --- |`,
    ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${r.detail} |`),
    '',
    'Parent must attach SQL read-back from `cadm03.assignment_requests` + `iam.role_assignments` + `audit.events` (`action LIKE \'CADM03_%\'`).',
    '',
    `Generated: ${new Date().toISOString()}`,
  ].join('\n');
  fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
  process.exit(results.some((r) => !r.ok) ? 1 : 0);
}

run().catch((e) => {
  console.error(e);
  process.exit(1);
});
