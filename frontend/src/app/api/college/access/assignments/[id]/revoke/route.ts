import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole, invalidateRoleCache } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

type Params = { params: Promise<{ id: string }> };

export async function POST(_req: NextRequest, context: Params) {
  const { id } = await context.params;
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || (role !== 'college_admin' && role !== 'registrar')) {
    return NextResponse.json({ errorCode: 'FORBIDDEN', detail: 'College admin or registrar required' }, { status: 403 });
  }

  const path = `/api/v1/cadm/03/assignments/${encodeURIComponent(id)}/revoke`;
  try {
    const res = await fetchFromGateway(path, { method: 'POST', requireAuth: true });
    const data = await res.json().catch(() => ({}));
    if (res.ok && typeof data?.subjectUserId === 'string' && data.subjectUserId) {
      invalidateRoleCache(data.subjectUserId);
    }
    return NextResponse.json(data, { status: res.status });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ errorCode: err.code, detail: err.message }, { status: err.status });
    }
    return NextResponse.json({ errorCode: 'UNAVAILABLE', detail: 'Roles and access service is not ready yet' }, { status: 503 });
  }
}