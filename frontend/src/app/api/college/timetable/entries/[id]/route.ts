import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { canWriteTimetableSlots } from '@/lib/auth/role-policy';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

/**
 * ACD-09 relational slot item BFF — PUT update / DELETE soft-delete via Gateway.
 * F2: Java enforces CADM-04 department scope; BFF only role-gates write personas.
 */

const UpdateTimetableEntrySchema = z.object({
  timetableVersionId: z.string().uuid().optional(),
  sectionId: z.string().uuid().optional(),
  subjectId: z.string().uuid().optional(),
  employeeId: z.string().uuid().optional(),
  roomId: z.string().uuid().optional().nullable(),
  dayOfWeek: z.number().int().min(0).max(6).optional(),
  startTime: z.string().regex(/^\d{2}:\d{2}(:\d{2})?$/).optional(),
  endTime: z.string().regex(/^\d{2}:\d{2}(:\d{2})?$/).optional(),
  entryType: z.enum(['LECTURE', 'LAB', 'TUTORIAL', 'SEMINAR']).optional(),
});

function mapGatewayDenial(data: any, status: number, fallback: string) {
  const nested = data?.error && typeof data.error === 'object' ? data.error : {};
  const errorCode = nested.errorCode || nested.code || data.errorCode || data.code;
  const detail = data.detail || nested.message || data.message || fallback;
  return NextResponse.json(
    {
      type: data.type || (errorCode
        ? `https://campxsync.edu/errors/${String(errorCode).toLowerCase()}`
        : 'https://campxsync.edu/errors/gateway-error'),
      title: data.title || (status === 403 ? 'Forbidden' : 'Gateway Error'),
      status,
      detail,
      errorCode: errorCode || undefined,
    },
    { status }
  );
}

export async function PUT(
  req: NextRequest,
  ctx: { params: Promise<{ id: string }> }
) {
  try {
    const { id } = await ctx.params;
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);

    if (!resolution.success || !canWriteTimetableSlots(resolution.session.role)) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/forbidden',
          title: 'Forbidden',
          status: 403,
          detail: 'Role is not authorized to manage timetable slots (matrix ACD-09 / G-R04-01).',
        },
        { status: 403 }
      );
    }

    const body = await req.json();
    const parsed = UpdateTimetableEntrySchema.safeParse(body);
    if (!parsed.success) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/validation-failed',
          title: 'Validation Failed',
          status: 400,
          detail: parsed.error.errors.map((e) => `${e.path.join('.')}: ${e.message}`).join(', '),
        },
        { status: 400 }
      );
    }

    const payload = { ...parsed.data };
    if (payload.startTime && payload.startTime.length === 5) payload.startTime = `${payload.startTime}:00`;
    if (payload.endTime && payload.endTime.length === 5) payload.endTime = `${payload.endTime}:00`;

    const headers: Record<string, string> = { 'Content-Type': 'application/json' };
    if (resolution.session.collegeId) {
      headers['X-College-Id'] = resolution.session.collegeId;
    }

    const gatewayResponse = await fetchFromGateway(`/api/v1/academics/timetables/entries/${id}`, {
      method: 'PUT',
      headers,
      body: JSON.stringify(payload),
    });
    const data = await gatewayResponse.json().catch(() => ({}));
    if (!gatewayResponse.ok) {
      return mapGatewayDenial(data, gatewayResponse.status, 'Failed to update timetable slot via API Gateway.');
    }
    return NextResponse.json(data, { status: 200 });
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

export async function DELETE(
  _req: NextRequest,
  ctx: { params: Promise<{ id: string }> }
) {
  try {
    const { id } = await ctx.params;
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);

    if (!resolution.success || !canWriteTimetableSlots(resolution.session.role)) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/forbidden',
          title: 'Forbidden',
          status: 403,
          detail: 'Role is not authorized to manage timetable slots (matrix ACD-09 / G-R04-01).',
        },
        { status: 403 }
      );
    }

    const headers: Record<string, string> = {};
    if (resolution.session.collegeId) {
      headers['X-College-Id'] = resolution.session.collegeId;
    }

    const gatewayResponse = await fetchFromGateway(`/api/v1/academics/timetables/entries/${id}`, {
      method: 'DELETE',
      headers,
    });
    const data = await gatewayResponse.json().catch(() => ({}));
    if (!gatewayResponse.ok) {
      return mapGatewayDenial(data, gatewayResponse.status, 'Failed to delete timetable slot via API Gateway.');
    }
    return NextResponse.json(data, { status: 200 });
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
