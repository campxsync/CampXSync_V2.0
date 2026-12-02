import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

/** Roles allowed to call CADM-02 read BFF (Java / iam.has_permission remain authoritative). */
const CADM02_VIEW_ROLES = new Set(['college_admin', 'principal', 'hod', 'registrar']);
/** Mutations — College Admin only at BFF; Java still enforces iam.has_permission. */
const CADM02_MANAGE_ROLES = new Set(['college_admin']);
/** US-030 history — R04 only at BFF until owner opens to other actors. */
const CADM02_HISTORY_ROLES = new Set(['college_admin']);

/**
 * CADM-02 BFF — college user administration.
 * Proxies to gateway prefix /api/v1/cadm/02. No mock rows. R03/R28 have no access.
 */
export async function GET(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !CADM02_VIEW_ROLES.has(role)) {
    return NextResponse.json(
      { errorCode: 'FORBIDDEN', detail: 'You do not have access to this view' },
      { status: 403 }
    );
  }

  const { searchParams } = new URL(req.url);
  const view = searchParams.get('view') || 'overview';
  const userId = searchParams.get('userId');

  if (view === 'history' && !CADM02_HISTORY_ROLES.has(role)) {
    return NextResponse.json(
      { errorCode: 'FORBIDDEN', detail: 'History is not available for your role.' },
      { status: 403 }
    );
  }

  let path: string;
  switch (view) {
    case 'overview':
      path = '/api/v1/cadm/02/overview';
      break;
    case 'list':
      path = '/api/v1/cadm/02/users';
      break;
    case 'detail':
      if (!userId) {
        return NextResponse.json({ errorCode: 'BAD_REQUEST', detail: 'userId required' }, { status: 400 });
      }
      path = `/api/v1/cadm/02/users/${encodeURIComponent(userId)}`;
      break;
    case 'history':
      path = '/api/v1/cadm/02/history';
      break;
    case 'auth-capabilities':
      path = '/api/v1/cadm/02/auth/capabilities';
      break;
    default:
      return NextResponse.json({ errorCode: 'BAD_REQUEST', detail: 'Unknown view' }, { status: 400 });
  }

  // US-031 DEV fault switch — forward only known safe fault tokens.
  const fault = searchParams.get('fault');
  if (
    fault &&
    /^(empty|no-categories|handover-absent|wrong-college|revoked|auth-unavailable|audit-unavailable|network|service)$/i.test(
      fault
    )
  ) {
    path += (path.includes('?') ? '&' : '?') + `fault=${encodeURIComponent(fault)}`;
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
        : { errorCode: 'UNAVAILABLE', detail: 'User administration service is not ready yet' },
      { status: res.status }
    );
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ errorCode: err.code, detail: err.message }, { status: err.status });
    }
    return NextResponse.json(
      { errorCode: 'UNAVAILABLE', detail: 'User administration service is not ready yet' },
      { status: 503 }
    );
  }
}

/** US-018 — BFF write gate; R31/R03/R28 never mutate. Java remains authoritative. */
export async function POST(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !CADM02_MANAGE_ROLES.has(role)) {
    return NextResponse.json(
      {
        errorCode: 'FORBIDDEN',
        detail: 'You do not have permission for this action.',
        blocked: true,
      },
      { status: 403 }
    );
  }

  const { searchParams } = new URL(req.url);
  const action = searchParams.get('action') || 'invite';
  let path = '/api/v1/cadm/02/invite';
  if (action === 'invite-audit') path = '/api/v1/cadm/02/invite/audit-sequence';
  if (action === 'deactivate') path = '/api/v1/cadm/02/deactivate';
  if (action === 'reactivate') path = '/api/v1/cadm/02/reactivate';
  // DEV fault switch — US-028 invite/lifecycle partials + US-032 authority revoked mid-session.
  const fault = searchParams.get('fault');
  if (
    fault &&
    ((action === 'invite-audit' && /^(intent-unavailable|outcome-unconfirmed)$/i.test(fault)) ||
      ((action === 'deactivate' || action === 'reactivate') &&
        /^(auth-ok-profile-fail|profile-ok-auth-fail|profile-fail|revoked)$/i.test(fault)) ||
      /^(revoked)$/i.test(fault))
  ) {
    path += (path.includes('?') ? '&' : '?') + `fault=${encodeURIComponent(fault)}`;
  }

  try {
    const bodyText = await req.text();
    const res = await fetchFromGateway(path, {
      method: 'POST',
      requireAuth: true,
      body: bodyText || undefined,
      headers: bodyText ? { 'Content-Type': 'application/json' } : undefined,
    });
    const text = await res.text();
    let body: unknown = text;
    try {
      body = JSON.parse(text);
    } catch {
      /* keep */
    }
    return NextResponse.json(
      typeof body === 'object' && body !== null
        ? body
        : { errorCode: 'UNAVAILABLE', detail: 'User administration service is not ready yet' },
      { status: res.status }
    );
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ errorCode: err.code, detail: err.message }, { status: err.status });
    }
    return NextResponse.json(
      { errorCode: 'UNAVAILABLE', detail: 'User administration service is not ready yet' },
      { status: 503 }
    );
  }
}

/** US-022 — patch permitted display fields (fullName, username) via gateway. */
export async function PATCH(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !CADM02_MANAGE_ROLES.has(role)) {
    return NextResponse.json(
      {
        errorCode: 'FORBIDDEN',
        detail: 'You do not have permission for this action.',
        blocked: true,
      },
      { status: 403 }
    );
  }

  const { searchParams } = new URL(req.url);
  const userId = searchParams.get('userId');
  if (!userId) {
    return NextResponse.json({ errorCode: 'BAD_REQUEST', detail: 'userId required' }, { status: 400 });
  }

  let path = `/api/v1/cadm/02/users/${encodeURIComponent(userId)}`;
  const fault = searchParams.get('fault');
  if (fault && /^revoked$/i.test(fault)) {
    path += `?fault=${encodeURIComponent(fault)}`;
  }

  try {
    const bodyText = await req.text();
    const res = await fetchFromGateway(path, {
      method: 'PATCH',
      requireAuth: true,
      body: bodyText || undefined,
      headers: bodyText ? { 'Content-Type': 'application/json' } : undefined,
    });
    const text = await res.text();
    let body: unknown = text;
    try {
      body = JSON.parse(text);
    } catch {
      /* keep */
    }
    return NextResponse.json(
      typeof body === 'object' && body !== null
        ? body
        : { errorCode: 'UNAVAILABLE', detail: 'User administration service is not ready yet' },
      { status: res.status }
    );
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ errorCode: err.code, detail: err.message }, { status: err.status });
    }
    return NextResponse.json(
      { errorCode: 'UNAVAILABLE', detail: 'User administration service is not ready yet' },
      { status: 503 }
    );
  }
}
