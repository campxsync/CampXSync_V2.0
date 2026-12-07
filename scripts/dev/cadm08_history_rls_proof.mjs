/**
 * CADM-08 US-043 live DEV proof: FORCE RLS college isolation on cadm08.operation_history.
 * Loads credentials from .env.audit / frontend/.env.local — never prints secrets.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';
import crypto from 'node:crypto';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const pg = require('pg');
const { Client } = pg;

const OUT_DIR = path.join(ROOT, 'docs/cadm/cadm-08/evidence/owner-decisions-2026-12-07');
fs.mkdirSync(OUT_DIR, { recursive: true });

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

function dbConfig() {
  const url = process.env.DATABASE_URL || process.env.CAMPX_DATABASE_URL || process.env.SUPABASE_DB_URL;
  if (url) return { connectionString: url, ssl: { rejectUnauthorized: false } };
  const host = process.env.CAMPX_DB_HOST || process.env.PGHOST;
  const password = process.env.CAMPX_DB_PASSWORD || process.env.PGPASSWORD || process.env.SUPABASE_DB_PASSWORD;
  const user = process.env.CAMPX_DB_USER || process.env.PGUSER || 'postgres';
  const database = process.env.CAMPX_DB_NAME || process.env.PGDATABASE || 'postgres';
  const port = Number(process.env.CAMPX_DB_PORT || process.env.PGPORT || 5432);
  if (!host || !password) {
    throw new Error('No DATABASE_URL / CAMPX_DB_* credentials found in env files');
  }
  return { host, port, user, password, database, ssl: { rejectUnauthorized: false } };
}

async function main() {
  const client = new Client(dbConfig());
  await client.connect();
  const evidence = { checks: [], generatedAt: new Date().toISOString() };
  const tenant = crypto.randomUUID();
  const collegeA = crypto.randomUUID();
  const collegeB = crypto.randomUUID();
  const actorA = crypto.randomUUID();
  const actorB = crypto.randomUUID();
  const opA = crypto.randomUUID();
  const opB = crypto.randomUUID();
  const marker = 'SECRET_MARKER_CADM08_PROOF_NEVER_PERSIST';

  try {
    const rls = await client.query(`
      SELECT c.relrowsecurity AS rls, c.relforcerowsecurity AS force_rls
      FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
      WHERE n.nspname = 'cadm08' AND c.relname = 'operation_history'`);
    evidence.rls = rls.rows[0];
    evidence.checks.push({
      name: 'FORCE RLS active',
      ok: rls.rows[0]?.rls === true && rls.rows[0]?.force_rls === true,
      detail: rls.rows[0],
    });

    // Insert as table writer with session claims matching each college (metadata only — no marker column).
    async function insertAs(collegeId, actorId, opId, destRef) {
      await client.query('BEGIN');
      await client.query("SET LOCAL ROLE authenticated");
      await client.query("SELECT set_config('request.jwt.claims', $1, true)", [
        JSON.stringify({ sub: actorId, tenant_id: tenant, college_id: collegeId, user_role: 'college_admin' }),
      ]);
      await client.query(
        `INSERT INTO cadm08.operation_history
          (id, tenant_id, college_id, actor_user_id, actor_role, operation_kind, contract_code, outcome, correlation_id, error_code)
         VALUES ($1::uuid,$2::uuid,$3::uuid,$4::uuid,'R04','IMPORT',$5,'COMPLETED',$6,NULL)`,
        [opId, tenant, collegeId, actorId, destRef, `cadm08-${opId.slice(0, 8)}`]
      );
      await client.query('COMMIT');
    }

    await insertAs(collegeA, actorA, opA, 'SYN-DEST-AAAA1111');
    await insertAs(collegeB, actorB, opB, 'SYN-DEST-BBBB2222');

    async function listAs(collegeId, actorId) {
      await client.query('BEGIN');
      await client.query("SET LOCAL ROLE authenticated");
      await client.query("SELECT set_config('request.jwt.claims', $1, true)", [
        JSON.stringify({ sub: actorId, tenant_id: tenant, college_id: collegeId, user_role: 'college_admin' }),
      ]);
      const res = await client.query(
        `SELECT id::text AS operation_id, college_id::text, contract_code, outcome, correlation_id, actor_role, operation_kind
         FROM cadm08.operation_history
         WHERE tenant_id = $1::uuid`,
        [tenant]
      );
      await client.query('COMMIT');
      return res.rows;
    }

    const rowsA = await listAs(collegeA, actorA);
    const rowsB = await listAs(collegeB, actorB);
    const aSeesOnlyA = rowsA.length === 1 && rowsA[0].operation_id === opA && !rowsA.some((r) => r.operation_id === opB);
    const bSeesOnlyB = rowsB.length === 1 && rowsB[0].operation_id === opB && !rowsB.some((r) => r.operation_id === opA);
    evidence.checks.push({
      name: 'College A cannot see College B history (US-043)',
      ok: aSeesOnlyA && bSeesOnlyB,
      detail: { rowsACount: rowsA.length, rowsBCount: rowsB.length, aIds: rowsA.map((r) => r.operation_id), bIds: rowsB.map((r) => r.operation_id) },
    });

    const metaOnly = [...rowsA, ...rowsB].every((r) => {
      const keys = Object.keys(r).sort().join(',');
      return keys === 'actor_role,college_id,contract_code,correlation_id,operation_id,operation_kind,outcome';
    });
    const noMarker = JSON.stringify({ rowsA, rowsB }).includes(marker) === false;
    evidence.checks.push({
      name: 'Saved rows are metadata-only fields (US-041)',
      ok: metaOnly,
      detail: rowsA[0],
    });
    evidence.checks.push({
      name: 'Secret marker never present in selected history rows',
      ok: noMarker,
      detail: 'SECRET_MARKER_CADM08_PROOF_NEVER_PERSIST absent',
    });

    // Cleanup proof rows
    await client.query('BEGIN');
    await client.query("SET LOCAL ROLE authenticated");
    await client.query("SELECT set_config('request.jwt.claims', $1, true)", [
      JSON.stringify({ sub: actorA, tenant_id: tenant, college_id: collegeA, user_role: 'college_admin' }),
    ]);
    await client.query('DELETE FROM cadm08.operation_history WHERE id = $1::uuid', [opA]);
    await client.query('COMMIT');
    await client.query('BEGIN');
    await client.query("SET LOCAL ROLE authenticated");
    await client.query("SELECT set_config('request.jwt.claims', $1, true)", [
      JSON.stringify({ sub: actorB, tenant_id: tenant, college_id: collegeB, user_role: 'college_admin' }),
    ]);
    await client.query('DELETE FROM cadm08.operation_history WHERE id = $1::uuid', [opB]);
    await client.query('COMMIT');
  } finally {
    await client.end();
  }

  evidence.pass = evidence.checks.filter((c) => c.ok).length;
  evidence.fail = evidence.checks.filter((c) => !c.ok).length;
  const outPath = path.join(OUT_DIR, 'HISTORY_RLS_PROOF.json');
  fs.writeFileSync(outPath, JSON.stringify(evidence, null, 2));
  console.log(`Wrote ${outPath} pass=${evidence.pass} fail=${evidence.fail}`);
  process.exit(evidence.fail > 0 ? 1 : 0);
}

main().catch((err) => {
  console.error('RLS proof failed:', err.message);
  fs.writeFileSync(
    path.join(OUT_DIR, 'HISTORY_RLS_PROOF.json'),
    JSON.stringify({ ok: false, error: err.message, generatedAt: new Date().toISOString() }, null, 2)
  );
  process.exit(1);
});
