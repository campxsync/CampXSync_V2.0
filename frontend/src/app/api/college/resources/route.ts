import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

/** V1 CADM-05 allowlisted roles at BFF (server Java service also enforces CAMPX_CADM05_ALLOWLIST). */
const CADM05_VIEW_ROLES = new Set(['college_admin', 'principal', 'hod', 'registrar']);

export async function GET(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !CADM05_VIEW_ROLES.has(role)) {
    return NextResponse.json(
      { errorCode: 'CADM05_FORBIDDEN', message: 'You do not have access to Campus Resources.' },
      { status: 403 }
    );
  }

  const { searchParams } = new URL(req.url);
  if (searchParams.has('departmentId')) {
    return NextResponse.json(
      { errorCode: 'CADM05_DEPARTMENT_FILTER_UNSUPPORTED', message: 'Department filtering is not supported on Campus Resources.' },
      { status: 400 }
    );
  }

  const view = searchParams.get('view') || 'overview';
  const id = searchParams.get('id');
  const search = searchParams.get('search') || '';
  const limit = searchParams.get('limit') || '25';
  const offset = searchParams.get('offset') || '0';

  let path = '/api/v1/cadm/05/overview';
  switch (view) {
    case 'overview':
      path = '/api/v1/cadm/05/overview';
      break;
    case 'campuses': {
      const qs = new URLSearchParams({ limit, offset });
      if (search) qs.set('search', search);
      path = `/api/v1/cadm/05/campuses?${qs.toString()}`;
      break;
    }
    case 'campus-detail':
      if (!id) {
        return NextResponse.json({ errorCode: 'CADM05_BAD_REQUEST', message: 'id required' }, { status: 400 });
      }
      path = `/api/v1/cadm/05/campuses/${encodeURIComponent(id)}`;
      break;
    case 'rooms': {
      const qs = new URLSearchParams({ limit, offset });
      if (search) qs.set('search', search);
      path = `/api/v1/cadm/05/rooms?${qs.toString()}`;
      break;
    }
    case 'room-detail':
      if (!id) {
        return NextResponse.json({ errorCode: 'CADM05_BAD_REQUEST', message: 'id required' }, { status: 400 });
      }
      path = `/api/v1/cadm/05/rooms/${encodeURIComponent(id)}`;
      break;
    case 'decommissioned':
      path = '/api/v1/cadm/05/decommissioned';
      break;
    default:
      return NextResponse.json({ errorCode: 'CADM05_BAD_REQUEST', message: 'Unsupported view' }, { status: 400 });
  }

  try {
    const res = await fetchFromGateway(path, { method: 'GET' });
    const body = await res.json().catch(() => ({}));
    return NextResponse.json(body, { status: res.status });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ errorCode: 'CADM05_UNAUTHORIZED', message: err.message }, { status: err.status });
    }
    return NextResponse.json(
      { errorCode: 'CADM05_GATEWAY_UNAVAILABLE', message: 'API Gateway is currently unavailable.' },
      { status: 503 }
    );
  }
}
