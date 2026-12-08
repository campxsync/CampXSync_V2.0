/**
 * DEV probe: CADM-07 DocumentStorageClient → STM-06 evidence upload contract.
 * Prints status + safe error codes only (no secrets).
 */
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
function loadEnv(file) {
  if (!fs.existsSync(file)) return;
  for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)\s*$/);
    if (!m || process.env[m[1]]) continue;
    let v = m[2].trim();
    if ((v.startsWith('"') && v.endsWith('"')) || (v.startsWith("'") && v.endsWith("'"))) v = v.slice(1, -1);
    process.env[m[1]] = v;
  }
}
loadEnv(path.join(ROOT, '.env.audit'));
loadEnv(path.join(ROOT, 'frontend/.env.local'));

const secret = process.env.CAMPX_INTERNAL_SECRET || process.env.CAMPX_GATEWAY_HMAC_SECRET;
const base = process.env.CAMPX_STM06_BASE_URL || 'http://127.0.0.1:8098';
const pathApi = '/api/v1/documents/cadm07/evidence';
const tenantId = process.env.CAMPX_PROBE_TENANT || 'a0000000-0000-0000-0000-000000000001';
const collegeId = process.env.CAMPX_PROBE_COLLEGE || 'a0000000-0000-0000-0000-000000000002';
const userId = process.env.CAMPX_PROBE_USER || 'c7000000-0000-4000-8000-0000000000a1';
const role = process.env.CAMPX_PROBE_ROLE || 'R04';

if (!secret) {
  console.error('FAIL missing CAMPX_INTERNAL_SECRET');
  process.exit(2);
}

const pdf = Buffer.from('%PDF-1.4\n%CADM07-PROBE\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n');
const contentBase64 = pdf.toString('base64');
const bodyObj = {
  module: 'CADM07',
  classification: 'CADM07',
  controlRef: 'SEC-CTRL-001',
  fileName: 'probe.pdf',
  mimeType: 'application/pdf',
  sizeBytes: pdf.length,
  contentBase64,
};
const body = JSON.stringify(bodyObj);
const ts = Math.floor(Date.now() / 1000).toString();
const bodySha = crypto.createHash('sha256').update(body, 'utf8').digest('hex');
const canonical = `${ts}:POST:${pathApi}:${userId}:${tenantId}:${bodySha}`;
const signature = crypto.createHmac('sha256', secret).update(canonical, 'utf8').digest('hex');

console.log(JSON.stringify({
  base,
  pathApi,
  secretLen: secret.length,
  bodyLen: body.length,
  role,
  collegeId,
}, null, 2));

const res = await fetch(`${base}${pathApi}`, {
  method: 'POST',
  headers: {
    'Content-Type': 'application/json',
    'X-Tenant-Id': tenantId,
    'X-College-Id': collegeId,
    'X-User-Id': userId,
    'X-User-Role': role,
    'X-Internal-Service': 'cadm-07-probe',
    'X-Gateway-Timestamp': ts,
    'X-Gateway-Signature': signature,
  },
  body,
});
const text = await res.text();
const safe = text.slice(0, 800).replace(/[A-Za-z0-9+/=]{40,}/g, '[redacted]');
console.log(`status=${res.status}`);
console.log(safe);
process.exit(res.ok ? 0 : 1);
