import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

/**
 * BFF → API Gateway → Academic Calendar (ACD-07).
 * No direct DB access. Identity from verified Supabase JWT only.
 */

const CreateCalendarSchema = z.object({
  calendarCode: z.string().min(1).max(64),
  name: z.string().min(1).max(256),
  calendarType: z.enum(['ACADEMIC', 'HOLIDAY', 'EXAM', 'ADMINISTRATIVE']).optional(),
  academicYearId: z.string().uuid().optional(),
  academicYear: z.string().optional(),
  collegeId: z.string().uuid().optional(),
  description: z.string().optional(),
});

function unauthorized() {
  return NextResponse.json(
    {
      type: 'https://campxsync.edu/errors/forbidden',
      title: 'Forbidden',
      status: 403,
      detail: 'Unauthorized for academic calendar desk.',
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
    const path = qs ? `/api/v1/academics/calendars?${qs}` : '/api/v1/academics/calendars';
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
    console.error('college/academic-calendar GET failed', err);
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
    const parsed = CreateCalendarSchema.safeParse(body);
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

    const collegeId = parsed.data.collegeId || resolution.session.collegeId;
    const gatewayResponse = await fetchFromGateway('/api/v1/academics/calendars', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...collegeHeaders(collegeId),
      },
      body: JSON.stringify({
        calendarCode: parsed.data.calendarCode,
        name: parsed.data.name,
        calendarType: parsed.data.calendarType || 'ACADEMIC',
        academicYearId: parsed.data.academicYearId || 'a0000000-0000-0000-0000-000000000030',
        academicYear: parsed.data.academicYear || '2026-2027',
        collegeId,
        description: parsed.data.description,
        institutionId: 'INST-001',
        campusId: 'CAMPUS-001',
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
    console.error('college/academic-calendar POST failed', err);
    return NextResponse.json(
      { type: 'https://campxsync.edu/errors/upstream', title: 'Upstream Error', status: 502 },
      { status: 502 }
    );
  }
}
