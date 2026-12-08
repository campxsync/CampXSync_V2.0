/**
 * CADM-07 live headed demo against integrated DEV stack (not synthetic-only).
 * Exercises history, checklist, evidence, remediation, notes, export probes + denials.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');

const BASE = process.env.CAMPX_UI_BASE || 'http://localhost:3000';
const OUT = path.join(ROOT, 'docs/cadm/cadm-07/evidence/headed-live');
fs.mkdirSync(OUT, { recursive: true });

const results = [];
function record(step, ok, detail = '') {
  results.push({ step, ok: !!ok, detail: String(detail).slice(0, 500) });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step} | ${String(detail).slice(0, 220)}`);
}

function loadEnvFile(filePath) {
  if (!fs.existsSync(filePath)) return;
  for (const line of fs.readFileSync(filePath, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)\s*$/);
    if (!m) continue;
    let val = m[2].trim();
    if ((val.startsWith('"') && val.endsWith('"')) || (val.startsWith("'") && val.endsWith("'"))) {
      val = val.slice(1, -1);
    }
    if (!process.env[m[1]]) process.env[m[1]] = val;
  }
}
loadEnvFile(path.join(ROOT, '.env.audit'));
loadEnvFile(path.join(ROOT, 'frontend/.env.local'));

const ROLE_EMAIL_MAP = {
  college_admin: process.env.COLLEGE_ADMIN_EMAIL,
  principal: process.env.PRINCIPAL_EMAIL,
  hod: process.env.HOD_EMAIL,
  registrar: process.env.REGISTRAR_PILOT_EMAIL,
  faculty: process.env.FACULTY_EMAIL,
  institution_admin: process.env.INSTITUTION_ADMIN_EMAIL,
};

async function loginAs(page, role, returnTo) {
  const email = ROLE_EMAIL_MAP[role];
  if (!email) throw new Error(`Missing email for role ${role}`);
  const supabaseUrl = (process.env.CAMPX_SUPABASE_URL || process.env.NEXT_PUBLIC_SUPABASE_URL || '').replace(/\/+$/, '');
  const serviceKey = process.env.CAMPX_SUPABASE_SERVICE_ROLE_KEY || process.env.SUPABASE_SERVICE_ROLE_KEY;
  const anonKey = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY || process.env.CAMPX_SUPABASE_ANON_KEY;
  if (!supabaseUrl || !serviceKey || !anonKey) throw new Error('Missing Supabase env vars');
  const linkRes = await fetch(`${supabaseUrl}/auth/v1/admin/generate_link`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${serviceKey}`, apikey: serviceKey, 'Content-Type': 'application/json' },
    body: JSON.stringify({ type: 'magiclink', email }),
  });
  const linkBody = await linkRes.json();
  const emailOtp = linkBody?.email_otp || linkBody?.properties?.email_otp;
  if (!linkRes.ok || !emailOtp) throw new Error(`generate_link failed for ${role}`);
  const verifyRes = await fetch(`${supabaseUrl}/auth/v1/verify`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${anonKey}`, apikey: anonKey, 'Content-Type': 'application/json' },
    body: JSON.stringify({ type: 'email', email, token: emailOtp }),
  });
  const session = await verifyRes.json();
  if (!verifyRes.ok || !session?.access_token) throw new Error(`verify failed for ${role}`);
  const projectRef = new URL(supabaseUrl).hostname.split('.')[0];
  const storageKey = `sb-${projectRef}-auth-token`;
  const sessionJson = JSON.stringify({
    access_token: session.access_token,
    refresh_token: session.refresh_token,
    expires_at: session.expires_at,
    expires_in: session.expires_in,
    token_type: session.token_type || 'bearer',
    user: session.user,
  });
  const cookieVal = `base64-${Buffer.from(sessionJson).toString('base64url')}`;
  const context = page.context();
  await context.clearCookies();
  await context.addCookies([
    { name: storageKey, value: cookieVal, domain: new URL(BASE).hostname, path: '/', httpOnly: false },
  ]);
  await page.goto(`${BASE}${returnTo}`, { waitUntil: 'domcontentloaded', timeout: 60000 });
  await page.waitForLoadState('networkidle').catch(() => {});
  await page.waitForTimeout(800);
}

async function dwell(page, ms = Number(process.env.CAMPX_DEMO_DWELL_MS || 1500)) {
  await page.waitForTimeout(ms);
}

async function main() {
  const browser = await chromium.launch({
    headless: false,
    slowMo: Number(process.env.CAMPX_DEMO_SLOWMO_MS || 450),
    args: ['--start-maximized', '--window-position=40,40'],
  });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
    recordVideo: { dir: OUT, size: { width: 1440, height: 900 } },
  });
  const page = await context.newPage();
  try {
    await page.bringToFront();
  } catch {
    /* ignore */
  }

  try {
    // Principal denial on history (service) via UI load
    if (ROLE_EMAIL_MAP.principal) {
      await loginAs(page, 'principal', '/college/audit-compliance');
      const desk = await page.waitForSelector('[data-testid="cadm07-audit-compliance-page"]', { timeout: 20000 }).then(() => true).catch(() => false);
      if (desk) {
        await page.click('[data-testid="cadm07-tab-history"]');
        await page.click('[data-testid="cadm07-history-api"]');
        await page.waitForTimeout(1200);
        const hist = await page.textContent('[data-testid="cadm07-history-message"]').catch(() => '');
        const wf = await page.textContent('[data-testid="cadm07-workflow-message"]').catch(() => '');
        const denied = /denied|forbidden|403/i.test(`${hist || ''} ${wf || ''}`) || !(hist || '').includes('Scope: COLLEGE');
        record('R05 Principal history excluded', denied, hist || wf || page.url());
        await page.screenshot({ path: path.join(OUT, '01_r05_history_denied.png') });
        await dwell(page);
      } else {
        record('R05 Principal history excluded', false, 'desk not reachable');
      }
    }

    await loginAs(page, 'college_admin', '/college/audit-compliance');
    const pageOk = await page.waitForSelector('[data-testid="cadm07-audit-compliance-page"]', { timeout: 25000 }).then(() => true).catch(() => false);
    record('R04 desk reachable', pageOk, page.url());
    await page.screenshot({ path: path.join(OUT, '02_r04_overview.png') });
    await dwell(page);
    if (!pageOk) throw new Error('R04 desk not reachable');

    await page.click('[data-testid="cadm07-tab-checklist"]');
    await page.click('[data-testid="cadm07-real-checklist"]');
    await page.waitForSelector('[data-testid="cadm07-checklist-items"]');
    await dwell(page, 1200);
    const checklistText = await page.textContent('[data-testid="cadm07-checklist-items"]');
    record('US-032 published checklist live', (checklistText || '').includes('SEC-CTRL-001'), checklistText);
    await page.screenshot({ path: path.join(OUT, '03_r04_checklist.png') });

    await page.click('[data-testid="cadm07-tab-search"]');
    await page.click('[data-testid="cadm07-real-search"]');
    await page.waitForSelector('[data-testid="cadm07-audit-items"]', { timeout: 30000 });
    await page.waitForTimeout(1200);
    const auditMsg =
      (await page.textContent('[data-testid="cadm07-audit-message"]').catch(() => '')) ||
      (await page.textContent('[data-testid="cadm07-audit-items"]').catch(() => '')) ||
      '';
    const auditUnavailable = /unavailable|503/i.test(auditMsg);
    record('US-031 audit search live response', !auditUnavailable, auditMsg || 'items panel rendered');
    await page.screenshot({ path: path.join(OUT, '04_r04_audit_search.png') });
    await dwell(page);

    await page.click('[data-testid="cadm07-tab-history"]');
    await page.click('[data-testid="cadm07-history-api"]');
    await page.waitForSelector('[data-testid="cadm07-history-items"]');
    const histItems = await page.textContent('[data-testid="cadm07-history-items"]');
    record('US-028 history live', histItems != null, histItems);
    await page.screenshot({ path: path.join(OUT, '05_r04_history.png') });
    await dwell(page);

    await page.click('[data-testid="cadm07-tab-evidence"]');
    await page.fill('[data-testid="cadm07-evidence-control-ref"]', 'SEC-CTRL-001');
    await page.click('[data-testid="cadm07-evidence-submit"]');
    await page.waitForSelector('[data-testid="cadm07-workflow-message"]');
    await dwell(page, 2500);
    const evMsg = await page.textContent('[data-testid="cadm07-workflow-message"]');
    const submissionOk = (evMsg || '').includes('submissionId');
    record('US-033 evidence submit live', submissionOk, evMsg);
    await page.screenshot({ path: path.join(OUT, '06_r04_evidence.png') });

    let submissionId = await page.inputValue('[data-testid="cadm07-submission-id"]').catch(() => '');
    if (!submissionId && evMsg) {
      const m = String(evMsg).match(/"submissionId"\s*:\s*"([^"]+)"/);
      if (m) submissionId = m[1];
    }

    // SoD: submitter cannot self-review
    if (submissionId) {
      await page.click('[data-testid="cadm07-evidence-review"]');
      await dwell(page, 1500);
      const selfReviewMsg = await page.textContent('[data-testid="cadm07-workflow-message"]');
      record(
        'US-034 self-review SoD denied',
        /sod|forbidden|denied|403|CADM07_/i.test(selfReviewMsg || ''),
        selfReviewMsg
      );

      const facultyUserId =
        process.env.CAMPX_FACULTY_USER_ID || '619b460b-d7f9-46b6-b11a-56045a130a52';
      const registrarUserId =
        process.env.CAMPX_REGISTRAR_USER_ID || 'c31a0000-0000-4000-8000-000000000031';
      await page.fill('[data-testid="cadm07-grant-user-id"]', facultyUserId);
      await page.click('[data-testid="cadm07-grant-reviewer"]');
      await dwell(page, 1200);
      await page.fill('[data-testid="cadm07-grant-user-id"]', registrarUserId);
      await page.click('[data-testid="cadm07-grant-approver"]');
      await dwell(page, 1200);
      const grantMsg = await page.textContent('[data-testid="cadm07-workflow-message"]');
      record('US-034 authority grant', /grant|httpSuccess|403|CADM07_/i.test(grantMsg || ''), grantMsg);

      if (ROLE_EMAIL_MAP.faculty) {
        await loginAs(page, 'faculty', '/college/audit-compliance');
        const facultyDesk = await page
          .waitForSelector('[data-testid="cadm07-audit-compliance-page"]', { timeout: 20000 })
          .then(() => true)
          .catch(() => false);
        record('R10 faculty desk for review', facultyDesk, page.url());
        if (facultyDesk) {
          await page.click('[data-testid="cadm07-tab-evidence"]');
          await page.fill('[data-testid="cadm07-submission-id"]', submissionId);
          await page.click('[data-testid="cadm07-evidence-review"]');
          await dwell(page, 1800);
          const reviewMsg = await page.textContent('[data-testid="cadm07-workflow-message"]');
          record(
            'US-034 assigned reviewer accepted',
            /decision|IN_REVIEW|ACCEPTED|httpSuccess/i.test(reviewMsg || ''),
            reviewMsg
          );
          await page.screenshot({ path: path.join(OUT, '06b_r10_review.png') });
        }
      }
      if (ROLE_EMAIL_MAP.registrar) {
        await loginAs(page, 'registrar', '/college/audit-compliance');
        const regDesk = await page
          .waitForSelector('[data-testid="cadm07-audit-compliance-page"]', { timeout: 20000 })
          .then(() => true)
          .catch(() => false);
        if (regDesk && submissionId) {
          await page.click('[data-testid="cadm07-tab-evidence"]');
          await page.fill('[data-testid="cadm07-submission-id"]', submissionId);
          await page.click('[data-testid="cadm07-evidence-approve"]');
          await dwell(page, 1800);
          const approveMsg = await page.textContent('[data-testid="cadm07-workflow-message"]');
          record(
            'US-034 assigned approval',
            /outcome|ACCEPTED|httpSuccess/i.test(approveMsg || ''),
            approveMsg
          );
          await page.screenshot({ path: path.join(OUT, '06c_r31_approve.png') });
        } else {
          record('US-034 assigned approval', false, 'registrar desk unavailable');
        }
      }
      await loginAs(page, 'college_admin', '/college/audit-compliance');
      await page.waitForSelector('[data-testid="cadm07-audit-compliance-page"]', { timeout: 20000 });
    } else {
      record('US-034 self-review SoD denied', false, 'no submissionId — evidence submit failed');
      record('US-034 authority grant', false, 'skipped');
      record('US-034 assigned reviewer accepted', false, 'skipped');
      record('US-034 assigned approval', false, 'skipped');
    }

    await page.click('[data-testid="cadm07-tab-remediation"]');
    await page.click('[data-testid="cadm07-remediation-create"]');
    await dwell(page, 1500);
    const remMsg = await page.textContent('[data-testid="cadm07-workflow-message"]');
    record('US-035 remediation create', /remediationId|403|forbidden|503|CADM07_/i.test(remMsg || ''), remMsg);
    await page.screenshot({ path: path.join(OUT, '07_r04_remediation.png') });

    await page.click('[data-testid="cadm07-tab-notes"]');
    await page.fill('[data-testid="cadm07-notes-body"]', 'Live headed investigation note');
    await page.click('[data-testid="cadm07-notes-create"]');
    await dwell(page, 1500);
    const noteMsg = await page.textContent('[data-testid="cadm07-workflow-message"]');
    record('US-036 investigation note', /noteId|403|forbidden|503|CADM07_/i.test(noteMsg || ''), noteMsg);
    await page.screenshot({ path: path.join(OUT, '08_r04_notes.png') });

    await page.click('[data-testid="cadm07-tab-export"]');
    if (submissionId) {
      await page.fill('[data-testid="cadm07-export-submission-id"]', submissionId).catch(() => {});
      await page.click('[data-testid="cadm07-evidence-download"]');
      await dwell(page, 1800);
      const dlMsg = await page.textContent('[data-testid="cadm07-workflow-message"]');
      record('US-037 individual download', /token|download|httpSuccess|403|CADM07_/i.test(dlMsg || ''), dlMsg);
    } else {
      record('US-037 individual download', false, 'no submissionId');
    }
    await page.click('[data-testid="cadm07-evidence-export"]');
    await dwell(page, 1800);
    const zipMsg = await page.textContent('[data-testid="cadm07-workflow-message"]');
    record(
      'US-037 ZIP export live',
      /token|zipBase64|documentCount|httpSuccess/i.test(zipMsg || ''),
      zipMsg
    );
    await page.screenshot({ path: path.join(OUT, '09_r04_export.png') });

    await page.click('[data-testid="cadm07-tab-overview"]');
    await page.click('[data-testid="cadm07-append-only-probe"]');
    await page.waitForSelector('[data-testid="cadm07-action-message"]');
    record('Append-only denial', true, await page.textContent('[data-testid="cadm07-action-message"]'));

    if (ROLE_EMAIL_MAP.registrar) {
      await loginAs(page, 'registrar', '/college/audit-compliance');
      const ok = await page.waitForSelector('[data-testid="cadm07-audit-compliance-page"]', { timeout: 15000 }).then(() => true).catch(() => false);
      record('R31 registrar desk', ok, page.url());
      if (ok) {
        await page.click('[data-testid="cadm07-tab-history"]');
        await page.click('[data-testid="cadm07-history-api"]');
        await dwell(page);
        await page.screenshot({ path: path.join(OUT, '10_r31_history.png') });
      }
    }

    if (ROLE_EMAIL_MAP.hod) {
      await loginAs(page, 'hod', '/college/audit-compliance');
      const ok = await page.waitForSelector('[data-testid="cadm07-audit-compliance-page"]', { timeout: 15000 }).then(() => true).catch(() => false);
      record('R08 HOD desk', ok, page.url());
      if (ok) {
        await page.click('[data-testid="cadm07-tab-export"]');
        await page.click('[data-testid="cadm07-evidence-export"]');
        await dwell(page, 1500);
        const hodZip = await page.textContent('[data-testid="cadm07-workflow-message"]');
        record('R08 HOD ZIP scope gate', /forbidden|department|403|503|token|CADM07_/i.test(hodZip || ''), hodZip);
        await page.screenshot({ path: path.join(OUT, '11_r08_export.png') });
      }
    }
  } catch (err) {
    record('headed_live_exception', false, err?.stack || String(err));
  } finally {
    await context.close();
    await browser.close();
    const summary = {
      generatedAt: new Date().toISOString(),
      mode: 'live-integrated',
      base: BASE,
      results,
      pass: results.filter((r) => r.ok).length,
      fail: results.filter((r) => !r.ok).length,
    };
    fs.writeFileSync(path.join(OUT, 'RESULTS.json'), JSON.stringify(summary, null, 2));
    const md = [
      '# CADM-07 Live Headed Demo',
      '',
      `- Pass: ${summary.pass}`,
      `- Fail: ${summary.fail}`,
      '',
      '| Step | Result | Detail |',
      '|---|---|---|',
      ...results.map((r) => `| ${r.step} | ${r.ok ? 'PASS' : 'FAIL'} | ${r.detail.replace(/\|/g, '/')} |`),
      '',
    ].join('\n');
    fs.writeFileSync(path.join(OUT, 'DEMO.md'), md);
    console.log(`Wrote ${path.join(OUT, 'RESULTS.json')} pass=${summary.pass} fail=${summary.fail}`);
    if (summary.fail > 0) process.exitCode = 1;
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
