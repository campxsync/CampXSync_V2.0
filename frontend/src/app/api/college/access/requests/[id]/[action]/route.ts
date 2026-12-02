import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole, invalidateRoleCache } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

type Params = { params: Promise<{ id: string; action: string }> };

const ACTIONS = new Set(['cancel', 'approve', 'reject', 'apply']);

export async function POST(req: NextRequest, context: Params) {
  const { id, action } = await context.params;
  if (!ACTIONS.has(action)) {
    return NextResponse.json({ errorCode: 'BAD_REQUEST', detail: 'Unknown action' }, { status: 400 });
  }

  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role) {
    return NextResponse.json({ errorCode: 'FORBIDDEN', detail: 'You do not have access' }, { status: 403 });
  }

  if (action === 'approve' || action === 'reject') {
    if (role !== 'principal') {
      return NextResponse.json({ errorCode: 'FORBIDDEN', detail: 'Principal approval required' }, { status: 403 });
    }
  } else if (action === 'apply') {
    if (role !== 'college_admin' && role !== 'registrar') {
      return NextResponse.json({ errorCode: 'FORBIDDEN', detail: 'You do not have access to this action' }, { status: 403 });
    }
  } else if (action === 'cancel') {
    if (role !== 'college_admin' && role !== 'registrar') {
      return NextResponse.json({ errorCode: 'FORBIDDEN', detail: 'You do not have access to this action' }, { status: 403 });
    }
  }

  const bodyText = await req.text();
  const path = `/api/v1/cadm/03/requests/${encodeURIComponent(id)}/${action}`;

  try {
    const res = await fetchFromGateway(path, {
      method: 'POST',
      requireAuth: true,
      body: bodyText || undefined,
      headers: bodyText ? { 'Content-Type': 'application/json' } : undefined,
    });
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