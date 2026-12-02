import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

const VIEW_ROLES = new Set(['college_admin', 'registrar']);

export async function GET() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !VIEW_ROLES.has(role)) {
    return NextResponse.json(
      { errorCode: 'FORBIDDEN', detail: 'You do not have access to this view' },
      { status: 403 }
    );
  }

  try {
    const res = await fetchFromGateway('/api/v1/cadm/03/delegations', { method: 'GET', requireAuth: true });
    return NextResponse.json(await res.json().catch(() => ({})), { status: res.status });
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

export async function POST(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || role !== 'college_admin') {
    return NextResponse.json({ errorCode: 'FORBIDDEN', detail: 'College admin required' }, { status: 403 });
  }

  const bodyText = await req.text();
  try {
    const res = await fetchFromGateway('/api/v1/cadm/03/delegations', {
      method: 'POST',
      requireAuth: true,
      body: bodyText,
      headers: { 'Content-Type': 'application/json' },
    });
    return NextResponse.json(await res.json().catch(() => ({})), { status: res.status });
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