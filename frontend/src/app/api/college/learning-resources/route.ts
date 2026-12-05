import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

/**
 * BFF → API Gateway → Learning Resources (ACD-08 / LMS-07).
 * No direct DB access. Not CADM-05 /college/resources.
 * Identity from verified Supabase JWT only.
 */

const CreateResourceSchema = z
  .object({
    title: z.string().min(1).max(256),
    resourceType: z
      .enum([
        'SYLLABUS',
        'STUDY_MATERIAL',
        'REFERENCE_LINK',
        'LECTURE_NOTES',
        'LAB_MANUAL',
        'VIDEO',
        'QUESTION_BANK',
      ])
      .optional(),
    externalUrl: z.string().url().optional(),
    documentId: z.string().uuid().optional(),
    description: z.string().optional(),
    language: z.string().optional(),
    author: z.string().optional(),
  })
  .refine((v) => Boolean(v.externalUrl || v.documentId), {
    message: 'Either externalUrl or documentId is required',
  });

function unauthorized() {
  return NextResponse.json(
    {
      type: 'https://campxsync.edu/errors/forbidden',
      title: 'Forbidden',
      status: 403,
      detail: 'Unauthorized for learning resources desk.',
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
    const path = qs ? `/api/v1/academics/resources?${qs}` : '/api/v1/academics/resources';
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
    console.error('college/learning-resources GET failed', err);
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
    const parsed = CreateResourceSchema.safeParse(body);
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

    const gatewayResponse = await fetchFromGateway('/api/v1/academics/resources', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...collegeHeaders(resolution.session.collegeId),
      },
      body: JSON.stringify({
        title: parsed.data.title,
        name: parsed.data.title,
        resourceCode: `LR-${Date.now().toString(36).toUpperCase()}`,
        resourceType: parsed.data.resourceType || 'REFERENCE_LINK',
        type: parsed.data.resourceType || 'REFERENCE_LINK',
        externalUrl: parsed.data.externalUrl,
        documentId: parsed.data.documentId,
        description: parsed.data.description,
        language: parsed.data.language || 'en',
        author: parsed.data.author,
        collegeId: resolution.session.collegeId,
        campusId: resolution.session.collegeId,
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
    console.error('college/learning-resources POST failed', err);
    return NextResponse.json(
      { type: 'https://campxsync.edu/errors/upstream', title: 'Upstream Error', status: 502 },
      { status: 502 }
    );
  }
}
