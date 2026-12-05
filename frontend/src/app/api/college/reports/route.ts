import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

const CADM06_ROLES = new Set(['college_admin', 'principal', 'hod', 'registrar']);

export async function GET(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !CADM06_ROLES.has(role)) {
    return NextResponse.json(
      { error: 'CADM06_FORBIDDEN', message: 'You do not have access to College Reporting.' },
      { status: 403 }
    );
  }

  const { searchParams } = new URL(req.url);
  // Never accept a client-supplied college identifier (tenant sweep / Wave 1C).
  // Department identifier case is already refused as an unknown parameter downstream.
  if (searchParams.has('collegeId') || searchParams.has('college_id')) {
    return NextResponse.json(
      {
        error: 'CADM06_CLIENT_COLLEGE_ID_REJECTED',
        message: 'Client-supplied college identifiers are ignored. College scope comes only from verified identity.',
      },
      { status: 400 }
    );
  }

  const view = searchParams.get('view') || 'overview';
  const page = searchParams.get('page') || '1';
  const pageSize = searchParams.get('pageSize') || '25';
  const reportCode = searchParams.get('reportCode') || '';
  const runState = searchParams.get('runState') || '';

  let path = '/api/v1/cadm/06/overview';
  switch (view) {
    case 'overview':
      path = '/api/v1/cadm/06/overview';
      break;
    case 'dashboard':
      path = '/api/v1/cadm/06/dashboard';
      break;
    case 'available':
      path = '/api/v1/cadm/06/available';
      break;
    case 'catalogue':
      path = '/api/v1/cadm/06/catalogue';
      break;
    case 'history': {
      const qs = new URLSearchParams({ page, pageSize });
      if (reportCode) qs.set('reportCode', reportCode);
      if (runState) qs.set('runState', runState);
      path = `/api/v1/cadm/06/history?${qs.toString()}`;
      break;
    }
    case 'synthetic-definition':
      path = '/api/v1/cadm/06/synthetic/definition';
      break;
    case 'detail':
      path = `/api/v1/cadm/06/reports/${encodeURIComponent(reportCode)}`;
      break;
    default:
      return NextResponse.json({ error: 'CADM06_BAD_REQUEST', message: 'Unsupported view.' }, { status: 400 });
  }

  try {
    const res = await fetchFromGateway(path, { method: 'GET' });
    const data = await res.json().catch(() => ({}));
    return NextResponse.json(data, { status: res.status });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ error: 'CADM06_UNAUTHORIZED', message: err.message }, { status: err.status });
    }
    return NextResponse.json({ error: 'CADM06_GATEWAY_ERROR', message: 'Reporting service unavailable.' }, { status: 503 });
  }
}

export async function POST(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !CADM06_ROLES.has(role)) {
    return NextResponse.json(
      { error: 'CADM06_FORBIDDEN', message: 'You do not have access to College Reporting.' },
      { status: 403 }
    );
  }

  const body = await req.json().catch(() => ({} as Record<string, unknown>));
  if (
    Object.prototype.hasOwnProperty.call(body, 'collegeId') ||
    Object.prototype.hasOwnProperty.call(body, 'college_id') ||
    (body.payload &&
      typeof body.payload === 'object' &&
      (Object.prototype.hasOwnProperty.call(body.payload as object, 'collegeId') ||
        Object.prototype.hasOwnProperty.call(body.payload as object, 'college_id')))
  ) {
    return NextResponse.json(
      {
        error: 'CADM06_CLIENT_COLLEGE_ID_REJECTED',
        message: 'Client-supplied college identifiers are ignored. College scope comes only from verified identity.',
      },
      { status: 400 }
    );
  }

  const action = String(body.action || '');
  const reportCode = String(body.reportCode || '');

  let path = '';
  let payload: Record<string, unknown> = body.payload && typeof body.payload === 'object' ? (body.payload as Record<string, unknown>) : {};

  switch (action) {
    case 'synthetic-run':
      path = `/api/v1/cadm/06/synthetic/run?page=${encodeURIComponent(String(body.page || 1))}&pageSize=${encodeURIComponent(String(body.pageSize || 25))}`;
      break;
    case 'synthetic-settings':
      path = '/api/v1/cadm/06/synthetic/settings';
      payload = { enabled: Boolean(body.enabled) };
      break;
    case 'enable':
      path = `/api/v1/cadm/06/catalogue/${encodeURIComponent(reportCode)}/enable`;
      break;
    case 'disable':
      path = `/api/v1/cadm/06/catalogue/${encodeURIComponent(reportCode)}/disable`;
      break;
    case 'arrangement':
      path = '/api/v1/cadm/06/dashboard/arrangement';
      payload = { reportCode, cardPosition: Number(body.cardPosition || 0) };
      break;
    case 'arrangement-reset':
      path = '/api/v1/cadm/06/dashboard/arrangement/reset';
      break;
    case 'export':
      path = `/api/v1/cadm/06/reports/${encodeURIComponent(reportCode)}/export`;
      break;
    case 'schedule':
      path = '/api/v1/cadm/06/schedules';
      break;
    default:
      return NextResponse.json({ error: 'CADM06_BAD_REQUEST', message: 'Unsupported action.' }, { status: 400 });
  }

  try {
    const res = await fetchFromGateway(path, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
    const data = await res.json().catch(() => ({}));
    return NextResponse.json(data, { status: res.status });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ error: 'CADM06_UNAUTHORIZED', message: err.message }, { status: err.status });
    }
    return NextResponse.json({ error: 'CADM06_GATEWAY_ERROR', message: 'Reporting service unavailable.' }, { status: 503 });
  }
}
