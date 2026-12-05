import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

/**
 * BFF → API Gateway → Subject Management (ACD-03 / matrix ACD-04).
 * No direct DB access. Identity from verified Supabase JWT only.
 */

const CreateSubjectSchema = z
  .object({
    subjectCode: z.string().min(1).max(64).optional(),
    code: z.string().min(1).max(64).optional(),
    name: z.string().min(1).max(256),
    departmentId: z.string().optional(),
    credits: z.number().nonnegative().optional(),
    subjectType: z.string().optional(),
  })
  .refine((v) => !!(v.subjectCode || v.code), { message: 'subjectCode or code required' });

function unauthorized() {
  return NextResponse.json(
    {
      type: 'https://campxsync.edu/errors/forbidden',
      title: 'Forbidden',
      status: 403,
      detail: 'Unauthorized for subject management desk.',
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

    const params = new URLSearchParams(req.nextUrl.searchParams);
    if (!params.has('limit')) params.set('limit', '100');
    const path = `/api/v1/academics/subjects?${params.toString()}`;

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
    console.error('college/subjects GET failed', err);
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
    const parsed = CreateSubjectSchema.safeParse(body);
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

    const payload = {
      ...parsed.data,
      subjectCode: parsed.data.subjectCode || parsed.data.code,
    };

    const gatewayResponse = await fetchFromGateway('/api/v1/academics/subjects', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...collegeHeaders(resolution.session.collegeId),
      },
      body: JSON.stringify(payload),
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
    console.error('college/subjects POST failed', err);
    return NextResponse.json(
      { type: 'https://campxsync.edu/errors/upstream', title: 'Upstream Error', status: 502 },
      { status: 502 }
    );
  }
}
