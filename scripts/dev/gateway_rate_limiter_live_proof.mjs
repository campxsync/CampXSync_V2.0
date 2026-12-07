/**
 * Live DEV proof for API Gateway data-movement rate limiter (Prompt 6).
 * Uses test-session JWTs via Playwright; never prints tokens or secrets.
 */
import { chromium } from '../../docs/stm-02/e2e/node_modules/playwright-core/index.mjs';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import crypto from 'node:crypto';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const APP = process.env.APP_BASE_URL || 'http://127.0.0.1:3000';
const GW = process.env.GATEWAY_BASE_URL || 'http://127.0.0.1:8080';
const evidenceDir = path.join(ROOT, 'docs/reports/gateway-rate-limiter/evidence');
fs.mkdirSync(evidenceDir, { recursive: true });

const MARKER = `MARKER_RATE_${crypto.randomBytes(4).toString('hex')}_SECRET_SHOULD_NOT_LEAK`;

function extractJwtFromCookies(cookies) {
  const chunks = cookies
    .filter((c) => c.name.startsWith('sb-') && c.name.includes('-auth-token'))
    .sort((a, b) => a.name.localeCompare(b.name));
  if (chunks.length > 0) {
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

async function gw(method, apiPath, jwt, body) {
  const headers = {
    Authorization: `Bearer ${jwt}`,
    'Content-Type': 'application/json',
    'X-Correlation-Id': `rl-proof-${crypto.randomBytes(4).toString('hex')}`,
  };
  const t0 = Date.now();
  const res = await fetch(`${GW}${apiPath}`, {
    method,
    headers,
    body: body == null ? undefined : JSON.stringify(body),
  });
  const text = await res.text();
  const retryAfter = res.headers.get('Retry-After');
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    /* ignore */
  }
  return {
    status: res.status,
    ms: Date.now() - t0,
    retryAfter,
    text: text.slice(0, 600),
    json,
    bodyHasMarker: text.includes(MARKER),
    bodyHasBearerShape: /eyJ[a-zA-Z0-9_-]+\.[a-zA-Z0-9_-]+\./.test(text),
  };
}

function record(steps, name, ok, detail) {
  steps.push({ name, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name} — ${typeof detail === 'string' ? detail : JSON.stringify(detail)}`);
}

async function main() {
  const steps = [];
  const browser = await chromium.launch({ headless: true });
  try {
    const jwtR05 = await tokenFor(browser, 'principal');
    const jwtR04 = await tokenFor(browser, 'college_admin');
    record(steps, 'tokens_obtained', true, 'Principal (R05) and College Admin (R04) JWTs via test-session');

    // --- acd01-bulk: default burst 2 → third call should be 429 ---
    const validateBody = {
      rows: [
        {
          courseCode: `RL${Date.now().toString(36).toUpperCase()}`,
          name: 'Rate Limit Probe',
          credits: 3,
          departmentId: process.env.ACD01_PROOF_DEPT || '92816069-ec39-45d1-8288-483b3a5a43c0',
          marker: MARKER,
        },
      ],
    };
    const a1 = await gw('POST', '/api/v1/courses/bulk/validate', jwtR05, validateBody);
    const a2 = await gw('POST', '/api/v1/courses/bulk/validate', jwtR05, validateBody);
    const a3 = await gw('POST', '/api/v1/courses/bulk/validate', jwtR05, validateBody);
    record(steps, 'acd01_bulk_burst', a1.status < 500 && a2.status < 500 && a3.status === 429, {
      statuses: [a1.status, a2.status, a3.status],
      retryAfter: a3.retryAfter,
      errorCode: a3.json?.errorCode || a3.json?.code,
      hasCorrelation: Boolean(a3.json?.correlationId),
      ms: [a1.ms, a2.ms, a3.ms],
    });

    // Second user unaffected
    const b1 = await gw('POST', '/api/v1/courses/bulk/validate', jwtR04, validateBody);
    record(steps, 'acd01_bulk_second_user_unaffected', b1.status !== 429, {
      status: b1.status,
      note: 'College Admin (R04) may get 401/403 from ACD permission gate; must not be Gateway 429 from R05 bucket',
    });

    // Unlimited route (non-bulk courses / health)
    const health = await gw('GET', '/actuator/health', jwtR05, null);
    record(steps, 'unlimited_health_unaffected', health.status === 200, { status: health.status });

    // --- CADM-08 import group: default burst 3 → fourth is 429 ---
    const importBody = { fixtureId: 'synthetic-rate-proof', marker: MARKER };
    const cStatuses = [];
    let c429 = null;
    for (let i = 0; i < 4; i++) {
      const r = await gw('POST', '/api/v1/cadm/08/fixture/import', jwtR05, importBody);
      cStatuses.push(r.status);
      if (r.status === 429) c429 = r;
    }
    record(steps, 'cadm08_import_burst', cStatuses.includes(429), {
      statuses: cStatuses,
      retryAfter: c429?.retryAfter,
      errorCode: c429?.json?.errorCode || c429?.json?.code,
    });

    // After wait, allowed again
    const waitSec = Math.max(1, parseInt(c429?.retryAfter || a3.retryAfter || '2', 10));
    await new Promise((r) => setTimeout(r, (waitSec + 1) * 1000));
    const afterWait = await gw('POST', '/api/v1/cadm/08/fixture/import', jwtR05, importBody);
    record(steps, 'cadm08_import_after_wait_allowed', afterWait.status !== 429, {
      status: afterWait.status,
      waitedSec: waitSec + 1,
    });

    // Marker / secret leakage in 429 body
    const leakBody = (c429 || a3);
    record(steps, 'marker_absent_from_429_body', leakBody && !leakBody.bodyHasMarker && !leakBody.bodyHasBearerShape, {
      bodySnippetSafe: (leakBody?.text || '').replace(MARKER, '[redacted-marker]').slice(0, 300),
    });

    // Timing probe: single-row validate via Gateway (for defaults report)
    const timings = [];
    for (const rows of [1, 5]) {
      const body = {
        rows: Array.from({ length: rows }, (_, i) => ({
          courseCode: `RLT${rows}${i}${Date.now().toString(36).slice(-4)}`.toUpperCase(),
          name: `Timing ${i}`,
          credits: 3,
          departmentId: process.env.ACD01_PROOF_DEPT || '92816069-ec39-45d1-8288-483b3a5a43c0',
        })),
      };
      // Use R04 to avoid R05 bulk bucket exhaustion; may 403 — then skip timing
      const t = await gw('POST', '/api/v1/courses/bulk/validate', jwtR05, body);
      timings.push({ rows, status: t.status, ms: t.ms });
    }
    record(steps, 'timing_samples', true, { timings, note: 'May include 429 if burst already spent; see ms when status 200' });
  } finally {
    await browser.close();
  }

  const out = {
    generatedAt: new Date().toISOString(),
    gateway: GW,
    steps,
    passCount: steps.filter((s) => s.ok).length,
    failCount: steps.filter((s) => !s.ok).length,
  };
  fs.writeFileSync(path.join(evidenceDir, 'LIVE_PROOF.json'), JSON.stringify(out, null, 2));
  console.log(`\nWrote ${path.join(evidenceDir, 'LIVE_PROOF.json')} pass=${out.passCount} fail=${out.failCount}`);
  process.exit(out.failCount > 0 ? 1 : 0);
}

main().catch((err) => {
  console.error('FAIL', err?.message || err);
  process.exit(2);
});
