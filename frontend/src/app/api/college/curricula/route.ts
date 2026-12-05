import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

/**
 * BFF → API Gateway → Curriculum Management (ACD-02).
 * No direct DB access. Identity from verified Supabase JWT only.
 */

const CreateCurriculumSchema = z.object({
  code: z.string().min(1).max(64).optional(),
  name: z.string().min(1).max(256),
  programId: z.string().uuid(),
  academicPattern: z.string().optional(),
  academicYear: z.string().optional(),
});

function unauthorized() {
  return NextResponse.json(
    {
      type: 'https://campxsync.edu/errors/forbidden',
      title: 'Forbidden',
      status: 403,
      detail: 'Unauthorized for curriculum management desk.',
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
    const path = qs ? `/api/v1/academics/curricula?${qs}` : '/api/v1/academics/curricula';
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
    console.error('college/curricula GET failed', err);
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
    const parsed = CreateCurriculumSchema.safeParse(body);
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

    const gatewayResponse = await fetchFromGateway('/api/v1/academics/curricula', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...collegeHeaders(resolution.session.collegeId),
      },
      body: JSON.stringify({
        programId: parsed.data.programId,
        courseId: parsed.data.programId,
        code: parsed.data.code,
        academicPattern: parsed.data.code || parsed.data.academicPattern || 'CBCS',
        name: parsed.data.name,
        academicYear: parsed.data.academicYear || '2026-2027',
      }),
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
    console.error('college/curricula POST failed', err);
    return NextResponse.json(
      { type: 'https://campxsync.edu/errors/upstream', title: 'Upstream Error', status: 502 },
      { status: 502 }
    );
  }
}
