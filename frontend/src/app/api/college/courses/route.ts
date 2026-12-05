import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

/**
 * BFF → API Gateway → Course Management (ACD-01).
 * No direct DB access. Identity from verified Supabase JWT only.
 */

const CreateCourseSchema = z.object({
  courseCode: z.string().min(1).max(64),
  courseName: z.string().min(1).max(256),
  departmentId: z.string().optional(),
  totalCredits: z.number().positive().optional(),
  description: z.string().optional(),
  programId: z.string().uuid().optional(),
});

function unauthorized() {
  return NextResponse.json(
    {
      type: 'https://campxsync.edu/errors/forbidden',
      title: 'Forbidden',
      status: 403,
      detail: 'Unauthorized for course management desk.',
    },
    { status: 403 }
  );
}

function collegeHeaders(collegeId?: string | null): Record<string, string> | undefined {
  return collegeId ? { 'X-College-Id': collegeId } : undefined;
}

export async function GET(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);
    if (!resolution.success || resolution.session.role !== 'college_admin') {
      return unauthorized();
    }
    if (!resolution.session.tenantId || !resolution.session.userId) {
      return unauthorized();
    }

    const qs = req.nextUrl.searchParams.toString();
    const path = qs ? `/api/v1/academics/courses?${qs}` : '/api/v1/academics/courses';
    const gatewayResponse = await fetchFromGateway(path, {
      method: 'GET',
      headers: collegeHeaders(resolution.session.collegeId),
    });
    const data = await gatewayResponse.json().catch(() => ({}));
    return NextResponse.json(data, { status: gatewayResponse.status });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json(
        { type: 'https://campxsync.edu/errors/unauthorized', title: 'Unauthorized', status: err.status, detail: err.message },
        { status: err.status }
      );
    }
    console.error('college/courses GET failed', err);
    return NextResponse.json(
      { type: 'https://campxsync.edu/errors/upstream', title: 'Upstream Error', status: 502 },
      { status: 502 }
    );
  }
}

export async function POST(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);
    if (!resolution.success || resolution.session.role !== 'college_admin') {
      return unauthorized();
    }
    if (!resolution.session.tenantId || !resolution.session.userId) {
      return unauthorized();
    }

    const body = await req.json();
    const parsed = CreateCourseSchema.safeParse(body);
    if (!parsed.success) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/validation',
          title: 'Validation Error',
          status: 400,
          detail: parsed.error.issues.map((i) => i.message).join('; '),
        },
        { status: 400 }
      );
    }

    const gatewayResponse = await fetchFromGateway('/api/v1/academics/courses', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...collegeHeaders(resolution.session.collegeId),
      },
      body: JSON.stringify(parsed.data),
    });
    const data = await gatewayResponse.json().catch(() => ({}));
    return NextResponse.json(data, { status: gatewayResponse.status });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json(
        { type: 'https://campxsync.edu/errors/unauthorized', title: 'Unauthorized', status: err.status, detail: err.message },
        { status: err.status }
      );
    }
    console.error('college/courses POST failed', err);
    return NextResponse.json(
      { type: 'https://campxsync.edu/errors/upstream', title: 'Upstream Error', status: 502 },
      { status: 502 }
    );
  }
}
