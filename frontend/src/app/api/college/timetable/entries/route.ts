import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { canWriteTimetableSlots } from '@/lib/auth/role-policy';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

/**
 * ACD-05 Timetable entries BFF — Gateway JWT forward; schedule writes authorize via acd09.* (not adm09.*).
 */

const CreateTimetableEntrySchema = z.object({
  timetableVersionId: z.string().uuid('Valid timetable version ID required'),
  sectionId: z.string().uuid('Valid section ID required'),
  subjectId: z.string().uuid('Valid subject ID required'),
  employeeId: z.string().uuid('Valid faculty employee ID required'),
  roomId: z.string().uuid('Valid room ID required').optional(),
  dayOfWeek: z.number().int().min(0).max(6),
  startTime: z.string().regex(/^\d{2}:\d{2}(:\d{2})?$/, 'Time format must be HH:MM or HH:MM:SS'),
  endTime: z.string().regex(/^\d{2}:\d{2}(:\d{2})?$/, 'Time format must be HH:MM or HH:MM:SS'),
  entryType: z.enum(['LECTURE', 'LAB', 'TUTORIAL', 'SEMINAR']).default('LECTURE'),
  validFrom: z.string().optional(),
  validTo: z.string().optional(),
});

export async function GET(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);

    if (!resolution.success) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/forbidden',
          title: 'Forbidden',
          status: 403,
          detail: 'Unauthorized session.',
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

    const url = new URL(req.url);
    const qs = url.searchParams.toString();
    const path = qs
      ? `/api/v1/academics/timetables/entries?${qs}`
      : '/api/v1/academics/timetables/entries';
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

    // G-R04-01: R05/R08 timetable write + Decision 6 temporary R04 path; Java enforces acd09/acd05 (not adm09).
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
    const parseResult = CreateTimetableEntrySchema.safeParse(body);
    if (!parseResult.success) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/validation-failed',
          title: 'Validation Failed',
          status: 400,
          detail: parseResult.error.errors.map((e) => `${e.path.join('.')}: ${e.message}`).join(', '),
        },
        { status: 400 }
      );
    }

    const payload = parseResult.data;
    const normalizeTime = (t: string) => (t.length === 5 ? `${t}:00` : t);

    const gatewayPayload = {
      timetableVersionId: payload.timetableVersionId,
      sectionId: payload.sectionId,
      subjectId: payload.subjectId,
      employeeId: payload.employeeId,
      roomId: payload.roomId || null,
      dayOfWeek: payload.dayOfWeek,
      startTime: normalizeTime(payload.startTime),
      endTime: normalizeTime(payload.endTime),
      entryType: payload.entryType,
      validFrom: payload.validFrom || new Date().toISOString().split('T')[0],
      validTo: payload.validTo || null,
    };

    const headers: Record<string, string> = { 'Content-Type': 'application/json' };
    if (resolution.session.collegeId) {
      headers['X-College-Id'] = resolution.session.collegeId;
    }

    const gatewayResponse = await fetchFromGateway('/api/v1/academics/timetables/entries', {
      method: 'POST',
      headers,
      body: JSON.stringify(gatewayPayload),
    });
    const data = await gatewayResponse.json();

    if (!gatewayResponse.ok) {
      const nested = data?.error && typeof data.error === 'object' ? data.error : {};
      const errorCode = nested.errorCode || nested.code || data.errorCode || data.code;
      const detail =
        data.detail ||
        nested.message ||
        data.message ||
        'Failed to create timetable slot via API Gateway.';
      return NextResponse.json(
        {
          type: data.type || (errorCode
            ? `https://campxsync.edu/errors/${String(errorCode).toLowerCase()}`
            : 'https://campxsync.edu/errors/gateway-error'),
          title: data.title || (gatewayResponse.status === 403 ? 'Forbidden' : 'Gateway Error'),
          status: gatewayResponse.status,
          detail,
          errorCode: errorCode || undefined,
        },
        { status: gatewayResponse.status }
      );
    }

    return NextResponse.json(
      {
        success: true,
        message: 'Timetable entry added successfully.',
        entry: data.entry || data,
      },
      { status: 201 }
    );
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
