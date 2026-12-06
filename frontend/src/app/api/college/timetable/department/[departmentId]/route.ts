import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

/**
 * F2 proof path — proxies HOD department timetable view to Java.
 * Java binds CADM-04 assignment and denies mismatched departmentId.
 */
export async function GET(
  _req: NextRequest,
  ctx: { params: Promise<{ departmentId: string }> }
) {
  try {
    const { departmentId } = await ctx.params;
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);

    if (!resolution.success) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/unauthorized',
          title: 'Unauthorized',
          status: 401,
          detail: 'Authentication required.',
        },
        { status: 401 }
      );
    }

    const headers: Record<string, string> = {};
    if (resolution.session.collegeId) {
      headers['X-College-Id'] = resolution.session.collegeId;
    }

    const gatewayResponse = await fetchFromGateway(
      `/api/v1/academics/timetables/department/${encodeURIComponent(departmentId)}`,
      { method: 'GET', headers }
    );
    const data = await gatewayResponse.json().catch(() => ({}));
    if (!gatewayResponse.ok) {
      const nested = data?.error && typeof data.error === 'object' ? data.error : {};
      const errorCode = nested.errorCode || nested.code || data.errorCode;
      return NextResponse.json(
        {
          type: data.type || 'https://campxsync.edu/errors/forbidden',
          title: data.title || 'Forbidden',
          status: gatewayResponse.status,
          detail: data.detail || nested.message || data.message || 'Department timetable access denied.',
          errorCode: errorCode || undefined,
        },
        { status: gatewayResponse.status }
      );
    }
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
        detail: err.message || 'Unexpected error',
      },
      { status: 500 }
    );
  }
}
