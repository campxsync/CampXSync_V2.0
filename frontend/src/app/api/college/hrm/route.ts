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
      return NextResponse.json({ code: 'HRM01_UNAUTHORIZED', detail: 'Authentication required.' }, { status: 401 });
    }
    const { searchParams } = new URL(req.url);
    const endpoint = searchParams.get('endpoint') || 'employees';
    const allowed = new Set(['employees', 'directory', 'faculty/active', 'designations']);
    const path = allowed.has(endpoint) ? endpoint : 'employees';
    const qs = new URLSearchParams();
    for (const k of ['q', 'status', 'departmentId', 'collegeId', 'limit', 'offset']) {
      const v = searchParams.get(k);
      if (v) qs.set(k, v);
    }
    const queryStr = qs.toString() ? `?${qs.toString()}` : '';
    const gwRes = await fetchFromGateway(`/api/v1/hrm/01/${path}${queryStr}`, { method: 'GET' });
    const data = await gwRes.json().catch(() => ({}));
    return NextResponse.json(data, { status: gwRes.status });
  } catch (err: any) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ code: 'HRM01_GATEWAY_AUTH', detail: err.message }, { status: err.status });
    }
    return NextResponse.json({ code: 'HRM01_UNAVAILABLE', detail: err?.message || 'HRM-01 service unavailable.' }, { status: 503 });
  }
}

export async function POST(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);
    if (!resolution.success) {
      return NextResponse.json({ code: 'HRM01_UNAUTHORIZED', detail: 'Authentication required.' }, { status: 401 });
    }
    const body = await req.json();
    const gwRes = await fetchFromGateway('/api/v1/hrm/01/employees', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    const data = await gwRes.json().catch(() => ({}));
    return NextResponse.json(data, { status: gwRes.status });
  } catch (err: any) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ code: 'HRM01_GATEWAY_AUTH', detail: err.message }, { status: err.status });
    }
    return NextResponse.json({ code: 'HRM01_ERROR', detail: err?.message || 'HRM-01 request failed.' }, { status: 503 });
  }
}
