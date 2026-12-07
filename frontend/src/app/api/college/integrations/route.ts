import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

/** College Admin (R04), Principal (R05), Registrar (R31) only — no HOD (R08) in CADM-08 V1. */
const CADM08_ROLES = new Set(['college_admin', 'principal', 'registrar']);

export async function GET(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !CADM08_ROLES.has(role)) {
    return NextResponse.json(
      { error: 'CADM08_FORBIDDEN', message: 'You do not have access to College Integrations.' },
      { status: 403 }
    );
  }

  const { searchParams } = new URL(req.url);
  if (searchParams.has('collegeId') || searchParams.has('college_id')) {
    return NextResponse.json(
      {
        error: 'CADM08_CLIENT_COLLEGE_ID_REJECTED',
        message:
          'Client-supplied college identifiers are ignored. College scope comes only from verified identity.',
      },
      { status: 400 }
    );
  }

  const view = searchParams.get('view') || 'overview';
  let path = '/api/v1/cadm/08/overview';
  switch (view) {
    case 'overview':
      path = '/api/v1/cadm/08/overview';
      break;
    case 'catalogue':
      path = '/api/v1/cadm/08/catalogue';
      break;
    case 'fixture-catalogue':
      path = '/api/v1/cadm/08/fixture/catalogue';
      break;
    case 'export-status':
      path = '/api/v1/cadm/08/export/status';
      break;
    case 'history':
      path = '/api/v1/cadm/08/history';
      break;
    default:
      return NextResponse.json({ error: 'CADM08_BAD_REQUEST', message: 'Unsupported view.' }, { status: 400 });
  }

  try {
    const res = await fetchFromGateway(path, { method: 'GET' });
    const data = await res.json().catch(() => ({}));
    return NextResponse.json(data, { status: res.status });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ error: 'CADM08_UNAUTHORIZED', message: err.message }, { status: err.status });
    }
    return NextResponse.json(
      { error: 'CADM08_GATEWAY_ERROR', message: 'Integration service unavailable.' },
      { status: 503 }
    );
  }
}

export async function POST(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !CADM08_ROLES.has(role)) {
    return NextResponse.json(
      { error: 'CADM08_FORBIDDEN', message: 'You do not have access to College Integrations.' },
      { status: 403 }
    );
  }

  const body = await req.json().catch(() => ({} as Record<string, unknown>));
  if (
    Object.prototype.hasOwnProperty.call(body, 'collegeId') ||
    Object.prototype.hasOwnProperty.call(body, 'college_id')
  ) {
    return NextResponse.json(
      {
        error: 'CADM08_CLIENT_COLLEGE_ID_REJECTED',
        message: 'Client-supplied college identifiers are ignored.',
      },
      { status: 400 }
    );
  }

  const action = String(body.action || '');
  let path = '';
  const payload =
    body.payload && typeof body.payload === 'object'
      ? (body.payload as Record<string, unknown>)
      : body;

  switch (action) {
    case 'intake-validate':
      path = '/api/v1/cadm/08/intake/validate';
      break;
    case 'fixture-import':
      path = '/api/v1/cadm/08/fixture/import';
      break;
    case 'course-import-intake':
      path = '/api/v1/cadm/08/course-import/intake-check';
      break;
    case 'course-import-validate':
      path = '/api/v1/cadm/08/course-import/validate';
      break;
    case 'course-import-commit':
      path = '/api/v1/cadm/08/course-import/commit';
      break;
    case 'connector-test':
      path = '/api/v1/cadm/08/connector/test';
      break;
    case 'export':
      path = '/api/v1/cadm/08/export';
      break;
    default:
      return NextResponse.json({ error: 'CADM08_BAD_REQUEST', message: 'Unsupported action.' }, { status: 400 });
  }

  try {
    const res = await fetchFromGateway(path, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
    const data = await res.json().catch(() => ({}));
    const headers: Record<string, string> = {};
    const retryAfter = res.headers.get('Retry-After');
    if (retryAfter) headers['Retry-After'] = retryAfter;
    return NextResponse.json(data, { status: res.status, headers });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ error: 'CADM08_UNAUTHORIZED', message: err.message }, { status: err.status });
    }
    return NextResponse.json(
      { error: 'CADM08_GATEWAY_ERROR', message: 'Integration service unavailable.' },
      { status: 503 }
    );
  }
}
