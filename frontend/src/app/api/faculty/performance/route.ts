import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

export async function GET(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);
    if (!resolution.success) {
      return NextResponse.json({ code: 'HRM04_UNAUTHORIZED', detail: 'Authentication required.' }, { status: 401 });
    }
    const iamRole = String(resolution.session.iamRoleCode || resolution.session.role || '').toUpperCase();
    if (iamRole === 'COLLEGE_ADMIN' || iamRole === 'R04' || iamRole === 'ACADEMIC_ADMIN') {
      return NextResponse.json({ code: 'HRM04_FORBIDDEN_R04', detail: 'College Admin (R04) is excluded from HRM-04 per D-RBAC-M12.' }, { status: 403 });
    }
    const { searchParams } = new URL(req.url);
    const appraisalId = searchParams.get('appraisalId');
    const path = appraisalId ? `appraisals/${encodeURIComponent(appraisalId)}` : 'cycles';
    const gwRes = await fetchFromGateway(`/api/v1/hrm/04/${path}`, { method: 'GET' });
    const data = await gwRes.json().catch(() => ({}));
    return NextResponse.json(data, { status: gwRes.status });
  } catch (err: any) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ code: 'HRM04_GATEWAY_AUTH', detail: err.message }, { status: err.status });
    }
    return NextResponse.json({ code: 'HRM04_UNAVAILABLE', detail: err?.message || 'HRM-04 service unavailable.' }, { status: 503 });
  }
}

export async function POST(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);
    if (!resolution.success) {
      return NextResponse.json({ code: 'HRM04_UNAUTHORIZED', detail: 'Authentication required.' }, { status: 401 });
    }
    const iamRole = String(resolution.session.iamRoleCode || resolution.session.role || '').toUpperCase();
    if (iamRole === 'COLLEGE_ADMIN' || iamRole === 'R04' || iamRole === 'ACADEMIC_ADMIN') {
      return NextResponse.json({ code: 'HRM04_FORBIDDEN_R04', detail: 'College Admin (R04) is excluded from HRM-04 per D-RBAC-M12.' }, { status: 403 });
    }
    const body = await req.json();
    const target = typeof body?.targetPath === 'string' && body.targetPath.startsWith('/api/v1/hrm/04/')
      ? body.targetPath
      : '/api/v1/hrm/04/cycles';
    const gwRes = await fetchFromGateway(target, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body?.payload ?? body),
    });
    const data = await gwRes.json().catch(() => ({}));
    return NextResponse.json(data, { status: gwRes.status });
  } catch (err: any) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ code: 'HRM04_GATEWAY_AUTH', detail: err.message }, { status: err.status });
    }
    return NextResponse.json({ code: 'HRM04_UNAVAILABLE', detail: err?.message || 'HRM-04 service unavailable.' }, { status: 503 });
  }
}
