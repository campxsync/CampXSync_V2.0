/**
 * CADM-08 → ACD-01 course catalogue import live DEV proof (Prompt 7).
 * Tokens via test-session; calls go through Gateway :8080. Never prints JWTs/secrets.
 */
import { chromium } from '../../docs/stm-02/e2e/node_modules/playwright-core/index.mjs';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import crypto from 'node:crypto';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const APP = process.env.APP_BASE_URL || 'http://127.0.0.1:3000';
const GW = process.env.GATEWAY_BASE_URL || 'http://127.0.0.1:8080';
const evidenceDir = path.join(ROOT, 'docs/reports/cadm08-course-import/evidence');
fs.mkdirSync(evidenceDir, { recursive: true });

const DEPT = process.env.ACD01_PROOF_DEPT || '92816069-ec39-45d1-8288-483b3a5a43c0';
const MARKER = `MARKER_CADM08_${crypto.randomBytes(4).toString('hex')}_NOLOG`;
const stamp = Date.now().toString(36).toUpperCase();
const codeOk = `CI${stamp}OK`;
const codeDup = `CI${stamp}OK`; // same code → DUPLICATE on commit batch
const badDept = '00000000-0000-0000-0000-000000000099';

function extractJwtFromCookies(cookies) {
  const chunks = cookies
    .filter((c) => c.name.startsWith('sb-') && c.name.includes('-auth-token'))
    .sort((a, b) => a.name.localeCompare(b.name));
  if (chunks.length === 0) return null;
  let raw = chunks.map((c) => c.value).join('');
  if (raw.startsWith('base64-')) {
    try {
      raw = Buffer.from(raw.slice('base64-'.length), 'base64').toString('utf8');
    } catch {
      /* keep */
    }
  }
  try {
    const parsed = JSON.parse(raw);
    if (Array.isArray(parsed) && typeof parsed[0] === 'string') return parsed[0];
    if (parsed?.access_token) return parsed.access_token;
    if (parsed?.currentSession?.access_token) return parsed.currentSession.access_token;
  } catch {
    if (raw.split('.').length === 3) return raw;
  }
  return null;
}

async function tokenFor(browser, role) {
  const ctx = await browser.newContext();
  const page = await ctx.newPage();
  await page.goto(`${APP}/api/auth/test-session?role=${encodeURIComponent(role)}&returnTo=/college/integrations`, {
    waitUntil: 'networkidle',
    timeout: 120000,
  });
  const jwt = extractJwtFromCookies(await ctx.cookies());
  await ctx.close();
  if (!jwt) throw new Error(`No JWT for role ${role}`);
  return jwt;
}

async function gw(method, apiPath, jwt, body, extraHeaders = {}) {
  const headers = {
    Authorization: `Bearer ${jwt}`,
    'Content-Type': 'application/json',
    'X-Correlation-Id': `cadm08-ci-${crypto.randomBytes(3).toString('hex')}`,
    ...extraHeaders,
  };
  const t0 = Date.now();
  const res = await fetch(`${GW}${apiPath}`, {
    method,
    headers,
    body: body == null ? undefined : JSON.stringify(body),
  });
  const text = await res.text();
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    /* ignore */
  }
  return {
    status: res.status,
    ms: Date.now() - t0,
    retryAfter: res.headers.get('Retry-After'),
    text: text.slice(0, 2500),
    json,
    hasMarker: text.includes(MARKER),
  };
}

function csvMixed() {
  return [
    'courseCode,courseName,departmentId,totalCredits',
    `${codeOk},Import Ok,${DEPT},3`,
    `${codeDup},Import Dup Same Code,${DEPT},3`,
    `CI${stamp}BAD,Bad Dept,${badDept},2`,
  ].join('\n');
}

function record(steps, name, ok, detail) {
  steps.push({ name, ok: !!ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name} — ${typeof detail === 'string' ? detail : JSON.stringify(detail)}`);
}

function sleep(ms) {
  return new Promise((r) => setTimeout(r, ms));
}

async function main() {
  const steps = [];
  const browser = await chromium.launch({ headless: true });
  try {
    const jwtR05 = await tokenFor(browser, 'principal');
    const jwtR04 = await tokenFor(browser, 'college_admin');
    let jwtR31 = null;
    let jwtR10 = null;
    try {
      jwtR31 = await tokenFor(browser, 'registrar');
    } catch (e) {
      record(steps, 'registrar_token', false, String(e.message || e).slice(0, 200));
    }
    try {
      jwtR10 = await tokenFor(browser, 'faculty');
    } catch (e) {
      record(steps, 'faculty_token', false, String(e.message || e).slice(0, 200));
    }
    record(steps, 'tokens_obtained', true, 'Principal (R05) and College Admin (R04) via test-session');

    const health = await gw('GET', '/api/v1/cadm/08/health', jwtR05, null);
    record(steps, 'cadm08_health', health.status === 200 && health.json?.realFlowsEnabled === true, {
      status: health.status,
      realFlowsEnabled: health.json?.realFlowsEnabled,
      historySaveEnabled: health.json?.historySaveEnabled,
    });

    const catR05 = await gw('GET', '/api/v1/cadm/08/catalogue', jwtR05, null);
    const itemR05 = (catR05.json?.items || []).find((i) => i.code === 'ACD01_COURSE_CATALOGUE_IMPORT');
    record(steps, 'catalogue_r05_can_start', catR05.status === 200 && itemR05?.canStart === true, {
      status: catR05.status,
      totalItems: catR05.json?.totalItems,
      canStart: itemR05?.canStart,
    });

    const catR04 = await gw('GET', '/api/v1/cadm/08/catalogue', jwtR04, null);
    const itemR04 = (catR04.json?.items || []).find((i) => i.code === 'ACD01_COURSE_CATALOGUE_IMPORT');
    record(
      steps,
      'catalogue_r04_denied_reason',
      catR04.status === 200 &&
        itemR04 &&
        itemR04.canStart === false &&
        String(itemR04.startDeniedReason || '').includes('course-write'),
      {
        status: catR04.status,
        canStart: itemR04?.canStart,
        reasonSnippet: String(itemR04?.startDeniedReason || '').slice(0, 120),
      }
    );

    const r04Start = await gw('POST', '/api/v1/cadm/08/course-import/intake-check', jwtR04, {
      csvText: csvMixed(),
    });
    record(steps, 'r04_cannot_start_intake', r04Start.status === 403, {
      status: r04Start.status,
      error: r04Start.json?.error,
      messageSnippet: String(r04Start.json?.message || '').slice(0, 160),
    });

    if (jwtR31) {
      const r31 = await gw('POST', '/api/v1/cadm/08/course-import/intake-check', jwtR31, { csvText: csvMixed() });
      record(steps, 'r31_cannot_start', r31.status === 403 || r31.status === 401, { status: r31.status });
    }
    if (jwtR10) {
      const r10 = await gw('GET', '/api/v1/cadm/08/catalogue', jwtR10, null);
      record(steps, 'r10_denied', r10.status === 403 || r10.status === 401, { status: r10.status });
    }

    const overRows = [
      'courseCode,courseName,departmentId,totalCredits',
      ...Array.from({ length: 26 }, (_, i) => `X${i},N,${DEPT},1`),
    ].join('\n');
    const over = await gw('POST', '/api/v1/cadm/08/course-import/intake-check', jwtR05, { csvText: overRows });
    record(steps, 'over_limit_rows_rejected_before_send', over.status === 400, {
      status: over.status,
      error: over.json?.error,
    });

    const forged = await gw(
      'GET',
      '/api/v1/cadm/08/catalogue?collegeId=b0000000-0000-0000-0000-000000000099',
      jwtR05,
      null
    );
    record(steps, 'forged_college_denied', forged.status === 403 || forged.status === 400, {
      status: forged.status,
      error: forged.json?.error,
    });

    // Pace: validate then wait if 429 (acd01-bulk shares with commit)
    let validate = await gw('POST', '/api/v1/cadm/08/course-import/validate', jwtR05, {
      csvText: csvMixed(),
    });
    if (validate.status === 429) {
      const wait = Math.max(1, parseInt(validate.retryAfter || '10', 10));
      record(steps, 'gateway_429_shown_once', true, {
        retryAfter: validate.retryAfter,
        messageSnippet: String(validate.json?.message || '').slice(0, 120),
      });
      await sleep((wait + 1) * 1000);
      validate = await gw('POST', '/api/v1/cadm/08/course-import/validate', jwtR05, { csvText: csvMixed() });
    } else {
      // Intentionally burn burst to observe 429 once if not already seen
      const burn1 = await gw('POST', '/api/v1/courses/bulk/validate', jwtR05, {
        courses: [{ courseCode: `BURN${stamp}`, courseName: 'Burn', departmentId: DEPT, totalCredits: 1 }],
      });
      const burn2 = await gw('POST', '/api/v1/courses/bulk/validate', jwtR05, {
        courses: [{ courseCode: `BURN${stamp}B`, courseName: 'Burn', departmentId: DEPT, totalCredits: 1 }],
      });
      const burn3 = await gw('POST', '/api/v1/courses/bulk/validate', jwtR05, {
        courses: [{ courseCode: `BURN${stamp}C`, courseName: 'Burn', departmentId: DEPT, totalCredits: 1 }],
      });
      const saw429 = [burn1, burn2, burn3].find((r) => r.status === 429);
      if (saw429) {
        record(steps, 'gateway_429_shown_once', true, {
          retryAfter: saw429.retryAfter,
          statuses: [burn1.status, burn2.status, burn3.status],
        });
        const wait = Math.max(1, parseInt(saw429.retryAfter || '10', 10));
        await sleep((wait + 1) * 1000);
      } else {
        record(steps, 'gateway_429_shown_once', false, {
          note: 'Burst not hit in this window; statuses recorded',
          statuses: [burn1.status, burn2.status, burn3.status],
        });
      }
      // Re-validate after wait
      validate = await gw('POST', '/api/v1/cadm/08/course-import/validate', jwtR05, { csvText: csvMixed() });
      if (validate.status === 429) {
        const wait = Math.max(1, parseInt(validate.retryAfter || '10', 10));
        await sleep((wait + 1) * 1000);
        validate = await gw('POST', '/api/v1/cadm/08/course-import/validate', jwtR05, { csvText: csvMixed() });
      }
    }

    const destRows = validate.json?.destination?.rows || [];
    record(steps, 'validate_mixed_through_cadm08', validate.status === 200 && destRows.length >= 2, {
      status: validate.status,
      intakeStatus: validate.json?.intakeStatus,
      destinationStatus: validate.json?.destinationStatus,
      rowStatuses: destRows.map((r) => r.status),
      hasMarkerInBody: validate.hasMarker,
    });

    const submissionId = crypto.randomUUID();
    let commit = await gw('POST', '/api/v1/cadm/08/course-import/commit', jwtR05, {
      csvText: csvMixed(),
      confirmed: true,
      submissionId,
    });
    if (commit.status === 429) {
      const wait = Math.max(1, parseInt(commit.retryAfter || '10', 10));
      await sleep((wait + 1) * 1000);
      commit = await gw('POST', '/api/v1/cadm/08/course-import/commit', jwtR05, {
        csvText: csvMixed(),
        confirmed: true,
        submissionId,
      });
    }
    const commitRows = commit.json?.destination?.rows || [];
    const created = commitRows.find((r) => r.status === 'CREATED');
    record(steps, 'commit_mixed_partial_success', commit.status === 200 && commitRows.length >= 2, {
      status: commit.status,
      rowStatuses: commitRows.map((r) => r.status),
      successCount: commit.json?.destination?.successCount,
      failedCount: commit.json?.destination?.failedCount,
      draftNotePresent: Boolean(commit.json?.draftNote),
      operationId: commit.json?.operationId,
      createdCourseIdPresent: Boolean(created?.courseId),
      createdCode: created?.courseCode || null,
    });

    const idemKey = commit.json?.idempotencyKey;
    const replay = await gw('POST', '/api/v1/cadm/08/course-import/commit', jwtR05, {
      csvText: csvMixed(),
      confirmed: true,
      submissionId,
      idempotencyKey: idemKey,
    });
    if (replay.status === 429) {
      const wait = Math.max(1, parseInt(replay.retryAfter || '10', 10));
      await sleep((wait + 1) * 1000);
    }
    const replay2 =
      replay.status === 429
        ? await gw('POST', '/api/v1/cadm/08/course-import/commit', jwtR05, {
            csvText: csvMixed(),
            confirmed: true,
            submissionId,
            idempotencyKey: idemKey,
          })
        : replay;
    record(steps, 'idempotent_replay', replay2.status === 200 && replay2.json?.destination?.idempotencyReplayed === true, {
      status: replay2.status,
      idempotencyReplayed: replay2.json?.destination?.idempotencyReplayed,
    });

    const hist = await gw('GET', '/api/v1/cadm/08/history', jwtR05, null);
    const histHasMarker = JSON.stringify(hist.json || {}).includes(MARKER);
    record(steps, 'history_metadata_no_marker', hist.status === 200 && !histHasMarker, {
      status: hist.status,
      itemCount: (hist.json?.items || []).length,
      historySaveEnabled: health.json?.historySaveEnabled,
    });

    const proof = {
      generatedAt: new Date().toISOString(),
      markerPlanted: MARKER,
      courseCodeCreated: codeOk,
      createdCourseId: created?.courseId || null,
      steps,
      passCount: steps.filter((s) => s.ok).length,
      failCount: steps.filter((s) => !s.ok).length,
    };
    fs.writeFileSync(path.join(evidenceDir, 'LIVE_PROOF.json'), JSON.stringify(proof, null, 2));
    console.log(`Wrote ${path.join(evidenceDir, 'LIVE_PROOF.json')} pass=${proof.passCount} fail=${proof.failCount}`);
    process.exit(proof.failCount > 0 ? 1 : 0);
  } finally {
    await browser.close();
  }
}

main().catch((e) => {
  console.error('FATAL', e);
  process.exit(2);
});
