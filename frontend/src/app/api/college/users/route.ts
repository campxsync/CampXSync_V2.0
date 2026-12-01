import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

/**
 * CADM-02 BFF shell — college user administration.
 * Proxies to gateway prefix /api/v1/cadm/02 (service lands in S2). No mock rows.
 */
export async function GET(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  if (!resolution.success || resolution.session.role !== 'college_admin') {
    return NextResponse.json(
      { errorCode: 'FORBIDDEN', detail: 'You do not have access to this view' },
      { status: 403 }
    );
  }

  const { searchParams } = new URL(req.url);
  const view = searchParams.get('view') || 'overview';
  const userId = searchParams.get('userId');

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
    default:
      return NextResponse.json({ errorCode: 'BAD_REQUEST', detail: 'Unknown view' }, { status: 400 });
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
