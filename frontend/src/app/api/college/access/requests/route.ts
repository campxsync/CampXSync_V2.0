import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole, invalidateRoleCache } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

const SUBMIT_ROLES = new Set(['college_admin', 'registrar']);
const APPROVE_ROLES = new Set(['principal']);
const APPLY_REVOKE_ROLES = new Set(['college_admin']);

async function gate(role: string | null, allowed: Set<string>) {
  if (!role || !allowed.has(role)) {
    return NextResponse.json(
      { errorCode: 'FORBIDDEN', detail: 'You do not have access to this action' },
      { status: 403 }
    );
  }
  return null;
}

export async function POST(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role) {
    return NextResponse.json({ errorCode: 'FORBIDDEN', detail: 'You do not have access' }, { status: 403 });
  }

  const bodyText = await req.text();
  const denied = await gate(role, SUBMIT_ROLES);
  if (denied) return denied;

  try {
    const res = await fetchFromGateway('/api/v1/cadm/03/requests', {
      method: 'POST',
      requireAuth: true,
      body: bodyText,
      headers: { 'Content-Type': 'application/json' },
    });
    const data = await res.json().catch(() => ({}));
    if (res.ok) {
      let subjectId = typeof data?.subjectUserId === 'string' ? data.subjectUserId : '';
      if (!subjectId && bodyText) {
        try {
          const reqBody = JSON.parse(bodyText) as { subjectUserId?: string };
          if (typeof reqBody?.subjectUserId === 'string') subjectId = reqBody.subjectUserId;
        } catch {
          // ignore
        }
      }
      if (subjectId) invalidateRoleCache(subjectId);
    }
    return NextResponse.json(data, { status: res.status });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ errorCode: err.code, detail: err.message }, { status: err.status });
    }
    return NextResponse.json({ errorCode: 'UNAVAILABLE', detail: 'Roles and access service is not ready yet' }, { status: 503 });
  }
}