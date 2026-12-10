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
    const endpoint = searchParams.get('endpoint') || 'applications';
    const allowed = new Set([
      'applications',
      'leave-types',
      'policies',
      'holidays',
      'balances',
      'ledger',
      'delegations',
      'views/away-calendar',
      'views/register',
    ]);
    const path = allowed.has(endpoint) ? endpoint : 'applications';
    const qs = new URLSearchParams();
    for (const k of ['status', 'year', 'employeeId', 'fromDate', 'toDate', 'limit', 'offset']) {
      const v = searchParams.get(k);
      if (v) qs.set(k, v);
    }
    const queryStr = qs.toString() ? `?${qs.toString()}` : '';
    const gwRes = await fetchFromGateway(`/api/v1/hrm/02/${path}${queryStr}`, { method: 'GET' });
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
    const idem = req.headers.get('Idempotency-Key') || body?.idempotencyKey;
    const headers: Record<string, string> = { 'Content-Type': 'application/json' };
    if (idem) headers['Idempotency-Key'] = String(idem);
    const gwRes = await fetchFromGateway(target, {
      method: 'POST',
      headers,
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
