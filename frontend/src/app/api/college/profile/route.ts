import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

const ALLOWED_VIEWS = new Set([
  'overview',
  'profile',
  'effective-config',
  'colleges',
  'history',
]);

export async function GET(request: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  if (!resolution.success) {
    return NextResponse.json(
      { errorCode: 'FORBIDDEN', detail: 'You are not authorized for this action.' },
      { status: 403 }
    );
  }
  const allowed = ['college_admin', 'institution_admin', 'registrar', 'principal'];
  if (!allowed.includes(resolution.session.role)) {
    return NextResponse.json(
      { errorCode: 'FORBIDDEN', detail: 'You are not authorized for this action.' },
      { status: 403 }
    );
  }

  const view = request.nextUrl.searchParams.get('view') || 'overview';
  if (!ALLOWED_VIEWS.has(view)) {
    return NextResponse.json(
      { errorCode: 'CADM01_NOT_FOUND', detail: 'That page or action could not be found.' },
      { status: 404 }
    );
  }
  const selectedCollegeId = request.nextUrl.searchParams.get('selectedCollegeId');
  const fault = request.nextUrl.searchParams.get('fault');
  const revealValues = request.nextUrl.searchParams.get('revealValues');
  const endpoint = new URL(
    `/api/v1/cadm/01/${view}`,
    process.env.API_GATEWAY_URL || process.env.NEXT_PUBLIC_GATEWAY_URL || 'http://localhost:8080'
  );
  if (selectedCollegeId) endpoint.searchParams.set('selectedCollegeId', selectedCollegeId);
  if (fault) endpoint.searchParams.set('fault', fault);
  if (revealValues) endpoint.searchParams.set('revealValues', revealValues);

  try {
    const res = await fetchFromGateway(endpoint.toString(), {
      method: 'GET',
      requireAuth: true,
    });
    const text = await res.text();
    let body: unknown = text;
    try {
      body = JSON.parse(text);
    } catch {
      /* keep text */
    }
    return NextResponse.json(
      typeof body === 'object' && body
        ? body
        : { errorCode: 'UNAVAILABLE', detail: 'College Profile is temporarily unavailable.' },
      { status: res.status }
    );
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ errorCode: err.code, detail: err.message }, { status: err.status });
    }
    return NextResponse.json(
      {
        errorCode: 'UNAVAILABLE',
        detail: 'College Profile could not complete this action. Try again shortly.',
      },
      { status: 503 }
    );
  }
}

export async function POST(request: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  if (!resolution.success) {
    return NextResponse.json(
      { errorCode: 'FORBIDDEN', detail: 'You are not authorized for this action.' },
      { status: 403 }
    );
  }
  const allowed = ['college_admin', 'institution_admin', 'registrar', 'principal'];
  if (!allowed.includes(resolution.session.role)) {
    return NextResponse.json(
      { errorCode: 'FORBIDDEN', detail: 'You are not authorized for this action.' },
      { status: 403 }
    );
  }

  const fault = request.nextUrl.searchParams.get('fault');
  const endpoint = new URL(
    '/api/v1/cadm/01/profile',
    process.env.API_GATEWAY_URL || process.env.NEXT_PUBLIC_GATEWAY_URL || 'http://localhost:8080'
  );
  if (fault) endpoint.searchParams.set('fault', fault);

  try {
    const res = await fetchFromGateway(endpoint.toString(), {
      method: 'POST',
      requireAuth: true,
      headers: { 'Content-Type': 'application/json' },
      body: await request.text(),
    });
    const text = await res.text();
    let body: unknown = text;
    try {
      body = JSON.parse(text);
    } catch {
      /* keep */
    }
    return NextResponse.json(
      typeof body === 'object' && body ? body : { saved: false, detail: 'Save refused.' },
      { status: res.status }
    );
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ errorCode: err.code, detail: err.message }, { status: err.status });
    }
    return NextResponse.json(
      { saved: false, outcome: 'technical', detail: 'College Profile could not complete this action.' },
      { status: 503 }
    );
  }
}
