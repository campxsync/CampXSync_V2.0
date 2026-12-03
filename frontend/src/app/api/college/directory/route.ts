import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

/** V1 CADM-04 allowlisted roles at BFF (server Java service also enforces CAMPX_CADM04_ALLOWLIST). */
const CADM04_VIEW_ROLES = new Set(['college_admin', 'principal', 'hod', 'registrar', 'faculty']);

export async function GET(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !CADM04_VIEW_ROLES.has(role)) {
    return NextResponse.json(
      { errorCode: 'CADM04_FORBIDDEN', message: 'You do not have access to the administrative directory.' },
      { status: 403 }
    );
  }

  const { searchParams } = new URL(req.url);
  const view = searchParams.get('view') || 'overview';
  const id = searchParams.get('id');
  const search = searchParams.get('search') || '';
  const cursor = searchParams.get('cursor') || '';
  const limit = searchParams.get('limit') || '25';
  const status = searchParams.get('status') || '';
  const subjectRefId = searchParams.get('subjectRefId') || '';

  let path = '/api/v1/cadm/04/overview';
  switch (view) {
    case 'overview':
      path = '/api/v1/cadm/04/overview';
      break;
    case 'students': {
      const qs = new URLSearchParams({ search, limit });
      if (cursor) qs.set('cursor', cursor);
      path = `/api/v1/cadm/04/students?${qs.toString()}`;
      break;
    }
    case 'student-detail':
      if (!id) {
        return NextResponse.json({ errorCode: 'CADM04_BAD_REQUEST', message: 'id required' }, { status: 400 });
      }
      path = `/api/v1/cadm/04/students/${encodeURIComponent(id)}`;
      break;
    case 'faculty':
      path = `/api/v1/cadm/04/faculty?search=${encodeURIComponent(search)}&limit=${encodeURIComponent(limit)}`;
      break;
    case 'faculty-detail':
      if (!id) {
        return NextResponse.json({ errorCode: 'CADM04_BAD_REQUEST', message: 'id required' }, { status: 400 });
      }
      path = `/api/v1/cadm/04/faculty/${encodeURIComponent(id)}`;
      break;
    case 'findings': {
      const qs = new URLSearchParams();
      if (status) qs.set('status', status);
      path = `/api/v1/cadm/04/findings${qs.toString() ? `?${qs.toString()}` : ''}`;
      break;
    }
    case 'corrections':
      path = '/api/v1/cadm/04/corrections';
      break;
    case 'account-links':
      path = '/api/v1/cadm/04/account-links';
      break;
    case 'history':
      path = `/api/v1/cadm/04/history?subjectRefId=${encodeURIComponent(subjectRefId)}`;
      break;
    default:
      return NextResponse.json({ errorCode: 'CADM04_BAD_REQUEST', message: 'Unsupported view' }, { status: 400 });
  }

  try {
    const res = await fetchFromGateway(path, { method: 'GET' });
    const body = await res.json().catch(() => ({}));
    return NextResponse.json(body, { status: res.status });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ errorCode: 'CADM04_UNAUTHENTICATED', message: err.message }, { status: 401 });
    }
    return NextResponse.json(
      { errorCode: 'CADM04_GATEWAY_UNAVAILABLE', message: 'Directory gateway is unavailable.' },
      { status: 503 }
    );
  }
}

export async function POST(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !CADM04_VIEW_ROLES.has(role)) {
    return NextResponse.json(
      { errorCode: 'CADM04_FORBIDDEN', message: 'You do not have permission for this directory action.' },
      { status: 403 }
    );
  }

  const payload = await req.json().catch(() => ({}));
  const action = String(payload.action || '');
  let path = '';
  let method: 'POST' | 'PATCH' = 'POST';

  switch (action) {
    case 'create-finding':
      path = '/api/v1/cadm/04/findings';
      break;
    case 'transition-finding':
      if (!payload.id) return NextResponse.json({ errorCode: 'CADM04_BAD_REQUEST', message: 'id required' }, { status: 400 });
      path = `/api/v1/cadm/04/findings/${encodeURIComponent(String(payload.id))}/status`;
      method = 'PATCH';
      break;
    case 'create-correction':
      path = '/api/v1/cadm/04/corrections';
      break;
    case 'create-link-request':
      path = '/api/v1/cadm/04/account-links';
      break;
    case 'review-link-request':
      if (!payload.id) return NextResponse.json({ errorCode: 'CADM04_BAD_REQUEST', message: 'id required' }, { status: 400 });
      path = `/api/v1/cadm/04/account-links/${encodeURIComponent(String(payload.id))}/review`;
      method = 'PATCH';
      break;
    default:
      return NextResponse.json({ errorCode: 'CADM04_BAD_REQUEST', message: 'Unsupported action' }, { status: 400 });
  }

  try {
    const res = await fetchFromGateway(path, {
      method,
      body: JSON.stringify(payload),
    });
    const body = await res.json().catch(() => ({}));
    return NextResponse.json(body, { status: res.status });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ errorCode: 'CADM04_UNAUTHENTICATED', message: err.message }, { status: 401 });
    }
    return NextResponse.json(
      { errorCode: 'CADM04_GATEWAY_UNAVAILABLE', message: 'Directory gateway is unavailable.' },
      { status: 503 }
    );
  }
}
