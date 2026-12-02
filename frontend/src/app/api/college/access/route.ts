import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

/** CADM-03 S1 read — R04, R05, R31 only at BFF (R08 HOD explicitly refused; R03/R28 also refused). */
const CADM03_VIEW_ROLES = new Set(['college_admin', 'principal', 'registrar']);

/**
 * CADM-03 BFF — college roles & access (read paths).
 * Proxies to gateway prefix /api/v1/cadm/03. POST returns 501 for S1.
 */
export async function GET(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !CADM03_VIEW_ROLES.has(role)) {
    return NextResponse.json(
      { errorCode: 'FORBIDDEN', detail: 'You do not have access to this view' },
      { status: 403 }
    );
  }

  const { searchParams } = new URL(req.url);
  const view = searchParams.get('view') || 'overview';
  const assignmentId = searchParams.get('assignmentId');
  const subjectUserId = searchParams.get('subjectUserId');

  let path: string;
  switch (view) {
    case 'overview':
      path = '/api/v1/cadm/03/overview';
      break;
    case 'catalogue':
      path = '/api/v1/cadm/03/catalogue';
      break;
    case 'assignments':
      path = '/api/v1/cadm/03/assignments';
      break;
    case 'detail':
      if (!assignmentId) {
        return NextResponse.json(
          { errorCode: 'BAD_REQUEST', detail: 'assignmentId required' },
          { status: 400 }
        );
      }
      path = `/api/v1/cadm/03/assignments/${encodeURIComponent(assignmentId)}`;
      break;
    case 'effective':
      if (!subjectUserId) {
        return NextResponse.json(
          { errorCode: 'BAD_REQUEST', detail: 'subjectUserId required' },
          { status: 400 }
        );
      }
      path = `/api/v1/cadm/03/effective-access?subjectUserId=${encodeURIComponent(subjectUserId)}`;
      break;
    case 'audit':
      path = '/api/v1/cadm/03/audit-trail';
      if (searchParams.get('actionPrefix')) {
        path += `?actionPrefix=${encodeURIComponent(searchParams.get('actionPrefix')!)}`;
      }
      break;
    case 'review': {
      const q = new URLSearchParams();
      const status = searchParams.get('status');
      const role = searchParams.get('role');
      const expiredOnly = searchParams.get('expiredOnly');
      if (status) q.set('status', status);
      if (role) q.set('role', role);
      if (expiredOnly) q.set('expiredOnly', expiredOnly);
      const qs = q.toString();
      path = `/api/v1/cadm/03/access-review${qs ? `?${qs}` : ''}`;
      break;
    }
    case 'notifications':
      path = '/api/v1/cadm/03/notifications';
      break;
    case 'delegations':
      path = '/api/v1/cadm/03/delegations';
      break;
    default:
      return NextResponse.json({ errorCode: 'BAD_REQUEST', detail: 'Unknown view' }, { status: 400 });
  }

  try {
    const res = await fetchFromGateway(path, { method: 'GET', requireAuth: true });
    const text = await res.text();
    let body: unknown = text;
    try {
      body = JSON.parse(text);
    } catch {
      /* keep text */
    }
    return NextResponse.json(
      typeof body === 'object' && body !== null
        ? body
        : { errorCode: 'UNAVAILABLE', detail: 'Roles and access service is not ready yet' },
      { status: res.status }
    );
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ errorCode: err.code, detail: err.message }, { status: err.status });
    }
    return NextResponse.json(
      { errorCode: 'UNAVAILABLE', detail: 'Roles and access service is not ready yet' },
      { status: 503 }
    );
  }
}
