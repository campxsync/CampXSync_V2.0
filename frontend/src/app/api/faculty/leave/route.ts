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
      return NextResponse.json({ code: 'HRM02_UNAUTHORIZED', detail: 'Authentication required.' }, { status: 401 });
    }
    const { searchParams } = new URL(req.url);
    const endpoint = searchParams.get('endpoint') || 'balances';
    const allowed = new Set(['balances', 'applications', 'ledger', 'leave-types', 'holidays']);
    const path = allowed.has(endpoint) ? endpoint : 'balances';
    const gwRes = await fetchFromGateway(`/api/v1/hrm/02/${path}`, { method: 'GET' });
    const data = await gwRes.json().catch(() => ({}));
    return NextResponse.json(data, { status: gwRes.status });
  } catch (err: any) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ code: 'HRM02_GATEWAY_AUTH', detail: err.message }, { status: err.status });
    }
    return NextResponse.json({ code: 'HRM02_UNAVAILABLE', detail: err?.message || 'HRM-02 service unavailable.' }, { status: 503 });
  }
}

export async function POST(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);
    if (!resolution.success) {
      return NextResponse.json({ code: 'HRM02_UNAUTHORIZED', detail: 'Authentication required.' }, { status: 401 });
    }
    const body = await req.json();
    const target = typeof body?.targetPath === 'string' && body.targetPath.startsWith('/api/v1/hrm/02/')
      ? body.targetPath
      : '/api/v1/hrm/02/applications';
    const gwRes = await fetchFromGateway(target, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body?.payload ?? body),
    });
    const data = await gwRes.json().catch(() => ({}));
    return NextResponse.json(data, { status: gwRes.status });
  } catch (err: any) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ code: 'HRM02_GATEWAY_AUTH', detail: err.message }, { status: err.status });
    }
    return NextResponse.json({ code: 'HRM02_UNAVAILABLE', detail: err?.message || 'HRM-02 service unavailable.' }, { status: 503 });
  }
}
