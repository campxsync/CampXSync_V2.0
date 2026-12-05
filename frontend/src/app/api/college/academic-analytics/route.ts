import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

/**
 * BFF → API Gateway → ACD-10 Academic Analytics (:8092).
 * Export intentionally not exposed (G-EXP-01 fail-closed).
 */

function unauthorized() {
  return NextResponse.json(
    {
      type: 'https://campxsync.edu/errors/forbidden',
      title: 'Forbidden',
      status: 403,
      detail: 'Unauthorized for academic analytics desk.',
    },
    { status: 403 }
  );
}

export async function GET(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);
    if (!resolution.success || resolution.session.role !== 'college_admin') {
      return unauthorized();
    }
    if (!resolution.session.tenantId || !resolution.session.userId) {
      return unauthorized();
    }

    const period = req.nextUrl.searchParams.get('period') || '2026-27';
    const from = req.nextUrl.searchParams.get('from');
    const to = req.nextUrl.searchParams.get('to');
    const qs = new URLSearchParams({ role: 'college_admin', period });
    if (from) qs.set('from', from);
    if (to) qs.set('to', to);

    const headers = resolution.session.collegeId
      ? { 'X-College-Id': resolution.session.collegeId }
      : undefined;

    const gatewayResponse = await fetchFromGateway(
      `/api/v1/academics/analytics/dashboard?${qs.toString()}`,
      { method: 'GET', headers }
    );
    const data = await gatewayResponse.json().catch(() => ({}));
    return NextResponse.json(data, { status: gatewayResponse.status });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/unauthorized',
          title: 'Unauthorized',
          status: err.status,
          detail: err.message,
        },
        { status: err.status }
      );
    }
    console.error('college/academic-analytics GET failed', err);
    return NextResponse.json(
      { type: 'https://campxsync.edu/errors/upstream', title: 'Upstream Error', status: 502 },
      { status: 502 }
    );
  }
}

/** G-EXP-01: analytics export is not offered via college BFF. */
export async function POST() {
  return NextResponse.json(
    {
      type: 'https://campxsync.edu/errors/forbidden',
      title: 'Forbidden',
      status: 403,
      detail:
        'Analytics export is fail-closed for all roles until a matrix capability decision (G-EXP-01).',
      code: 'ACD10_ANALYTICS_EXPORT_DISABLED',
    },
    { status: 403 }
  );
}
