import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { canWriteBatchMaster, gatewayActorRoleHint } from '@/lib/auth/role-policy';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

const CreateBatchSchema = z.object({
  batchCode: z
    .string()
    .min(2, 'Batch code is required')
    .max(64, 'Batch code must be at most 64 characters')
    .regex(/^[A-Za-z0-9][A-Za-z0-9._-]*$/, 'Batch code has invalid characters'),
  name: z.string().min(2, 'Batch name is required').max(120, 'Batch name is too long'),
  courseId: z.string().uuid('Valid program UUID is required (courseId → acd.programs)'),
  capacity: z.number().int().min(0).max(5000).optional(),
  semesterNo: z.number().int().min(0).max(20).optional(),
  curriculumId: z.string().uuid().optional(),
});

/**
 * G-R04-01 ACD-04 batch master BFF — Gateway JWT forward; Java enforces acd07.write|manage|write.own.
 */
export async function POST(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);

    if (!resolution.success || !canWriteBatchMaster(resolution.session.role)) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/forbidden',
          title: 'Forbidden',
          status: 403,
          detail: 'Role is not authorized to create academic batches (matrix ACD-07 / G-R04-01).',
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

    if (!resolution.session.collegeId) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/bad-request',
          title: 'Missing College Context',
          status: 400,
          detail: 'X-College-Id / college scope is required to create a batch master row.',
        },
        { status: 400 }
      );
    }

    const body = await req.json();
    const parsed = CreateBatchSchema.safeParse(body);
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

    const headers: Record<string, string> = {
      'Content-Type': 'application/json',
      'X-College-Id': resolution.session.collegeId,
      'X-User-Role':
        resolution.session.iamRoleCode || gatewayActorRoleHint(resolution.session.role),
    };

    const gatewayResponse = await fetchFromGateway('/api/v1/academics/batches', {
      method: 'POST',
      headers,
      body: JSON.stringify({
        batchCode: parsed.data.batchCode.trim().toUpperCase(),
        name: parsed.data.name.trim(),
        courseId: parsed.data.courseId,
        capacity: parsed.data.capacity ?? 60,
        semesterNo: parsed.data.semesterNo ?? 1,
        curriculumId: parsed.data.curriculumId,
      }),
    });

    const data = await gatewayResponse.json().catch(() => ({
      detail: 'Upstream batch service returned a non-JSON body',
    }));

    // Surface gateway/upstream failures honestly (including 502/503/504) — never fabricate 200.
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
    const message = err?.message || 'An unexpected error occurred.';
    const isUpstream =
      /ECONNREFUSED|ETIMEDOUT|fetch failed|network|socket/i.test(String(message));
    return NextResponse.json(
      {
        type: isUpstream
          ? 'https://campxsync.edu/errors/bad-gateway'
          : 'https://campxsync.edu/errors/internal-server-error',
        title: isUpstream ? 'Bad Gateway' : 'Internal Server Error',
        status: isUpstream ? 502 : 500,
        detail: message,
      },
      { status: isUpstream ? 502 : 500 }
    );
  }
}
