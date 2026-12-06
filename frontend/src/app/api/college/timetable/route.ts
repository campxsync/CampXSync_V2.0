import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

/**
 * ACD-05 Timetable root BFF — Gateway JWT forward only (no spoofable X-User-* identity).
 */

export async function GET(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);

    if (!resolution.success) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/unauthorized',
          title: 'Unauthorized',
          status: 401,
          detail: 'Authentication required to access timetables.',
        },
        { status: 401 }
      );
    }

    if (!resolution.session.tenantId) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/bad-request',
          title: 'Missing Tenant Context',
          status: 400,
          detail: 'No active tenant linked to user session.',
        },
        { status: 400 }
      );
    }

    const url = new URL(req.url);
    const qs = url.searchParams.toString();
    const path = qs
      ? `/api/v1/academics/timetables?${qs}`
      : '/api/v1/academics/timetables';
    const headers = resolution.session.collegeId
      ? { 'X-College-Id': resolution.session.collegeId }
      : undefined;

    const gatewayResponse = await fetchFromGateway(path, { method: 'GET', headers });
    const data = await gatewayResponse.json();
    return NextResponse.json(data, { status: gatewayResponse.status });
  } catch (err: any) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/unauthorized',
          title: 'Unauthorized',
          status: err.status,
          detail: err.message,
        },
        { status: err.status }
      );
    }
    return NextResponse.json(
      {
        type: 'https://campxsync.edu/errors/internal-server-error',
        title: 'Internal Server Error',
        status: 500,
        detail: err.message || 'An unexpected error occurred.',
      },
      { status: 500 }
    );
  }
}

export async function POST(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);

    // ACD-G-R04-01 E2: R04 college_admin removed from root publish gate; replacements stay denied.
    // Roots are seed/desk-bootstrap created — only platform_admin may POST this BFF.
    if (!resolution.success || resolution.session.role !== 'platform_admin') {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/forbidden',
          title: 'Forbidden',
          status: 403,
          detail: 'Timetable root publish is not available for this role.',
        },
        { status: 403 }
      );
    }

    if (!resolution.session.tenantId) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/bad-request',
          title: 'Missing Tenant Context',
          status: 400,
          detail: 'No active tenant linked to user session.',
        },
        { status: 400 }
      );
    }

    const body = await req.json();
    const headers: Record<string, string> = { 'Content-Type': 'application/json' };
    if (resolution.session.collegeId) {
      headers['X-College-Id'] = resolution.session.collegeId;
    }

    const gatewayResponse = await fetchFromGateway('/api/v1/academics/timetables', {
      method: 'POST',
      headers,
      body: JSON.stringify(body),
    });
    const data = await gatewayResponse.json();
    return NextResponse.json(data, { status: gatewayResponse.status === 200 ? 201 : gatewayResponse.status });
  } catch (err: any) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/unauthorized',
          title: 'Unauthorized',
          status: err.status,
          detail: err.message,
        },
        { status: err.status }
      );
    }
    return NextResponse.json(
      {
        type: 'https://campxsync.edu/errors/internal-server-error',
        title: 'Internal Server Error',
        status: 500,
        detail: err.message || 'An unexpected error occurred.',
      },
      { status: 500 }
    );
  }
}
