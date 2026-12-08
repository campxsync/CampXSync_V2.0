import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

function rejectClientCollegeId(body: any): NextResponse | null {
  if (body && typeof body === 'object' && ('collegeId' in body || 'college_id' in body)) {
    return NextResponse.json(
      { error: 'Client-supplied collegeId is not accepted; college comes from trusted context.' },
      { status: 400 }
    );
  }
  return null;
}

export async function GET(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);
    if (!resolution.success) {
      return NextResponse.json({ error: 'Unauthorized' }, { status: 401 });
    }
    const role = resolution.session.role;
    if (role !== 'principal' && role !== 'college_admin' && role !== 'platform_admin') {
      return NextResponse.json({ error: 'You do not have access to this timetable.' }, { status: 403 });
    }
    const view = new URL(req.url).searchParams.get('view') || 'contexts';
    const id = new URL(req.url).searchParams.get('id');
    const headers = resolution.session.collegeId ? { 'X-College-Id': resolution.session.collegeId } : undefined;

    let path = '/api/v1/academics/timetables/contexts';
    if (view === 'period-templates') path = '/api/v1/academics/timetables/period-templates';
    else if (view === 'versions' && id) path = `/api/v1/academics/timetables/${encodeURIComponent(id)}/versions`;

    const res = await fetchFromGateway(path, { method: 'GET', headers });
    const data = await res.json();
    return NextResponse.json(data, { status: res.status });
  } catch (err: any) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ error: err.message }, { status: err.status });
    }
    return NextResponse.json({ error: err?.message || 'Internal error' }, { status: 500 });
  }
}

export async function POST(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);
    if (!resolution.success) {
      return NextResponse.json({ error: 'Unauthorized' }, { status: 401 });
    }
    if (resolution.session.role !== 'principal' && resolution.session.role !== 'platform_admin') {
      return NextResponse.json({ error: 'Only Principal (R05) may modify or publish timetables.' }, { status: 403 });
    }

    const body = await req.json();
    const rejected = rejectClientCollegeId(body);
    if (rejected) return rejected;

    const action = String(body?.action || '');
    const headers: Record<string, string> = { 'Content-Type': 'application/json' };
    if (resolution.session.collegeId) headers['X-College-Id'] = resolution.session.collegeId;
    const idem = req.headers.get('idempotency-key');
    if (idem) headers['Idempotency-Key'] = idem;

    let path = '';
    let method: 'POST' | 'PUT' | 'DELETE' = 'POST';
    let payload: any = body;

    if (action === 'createDraft') {
      path = '/api/v1/academics/timetables/drafts';
    } else if (action === 'deleteDraft' && body?.timetableId) {
      path = `/api/v1/academics/timetables/drafts/${encodeURIComponent(body.timetableId)}`;
      method = 'DELETE';
      payload = undefined;
    } else if (action === 'createPeriodTemplate') {
      path = '/api/v1/academics/timetables/period-templates';
    } else if (action === 'updatePeriodTemplate' && body?.templateId) {
      path = `/api/v1/academics/timetables/period-templates/${encodeURIComponent(body.templateId)}`;
      method = 'PUT';
    } else if (action === 'bulkAddEntries' && body?.versionId) {
      path = `/api/v1/academics/timetables/versions/${encodeURIComponent(body.versionId)}/entries/bulk`;
    } else if (action === 'validateVersion' && body?.versionId) {
      path = `/api/v1/academics/timetables/versions/${encodeURIComponent(body.versionId)}/validate`;
    } else if (action === 'publishVersion' && body?.versionId) {
      path = `/api/v1/academics/timetables/versions/${encodeURIComponent(body.versionId)}/publish`;
    } else if (action === 'cloneTimetable' && body?.timetableId) {
      path = `/api/v1/academics/timetables/${encodeURIComponent(body.timetableId)}/clone`;
    } else {
      return NextResponse.json({ error: 'Unsupported timetable action' }, { status: 400 });
    }

    const res = await fetchFromGateway(path, {
      method,
      headers,
      body: payload !== undefined ? JSON.stringify(payload) : undefined,
    });
    const data = await res.json();
    return NextResponse.json(data, { status: res.status });
  } catch (err: any) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ error: err.message }, { status: err.status });
    }
    return NextResponse.json({ error: err?.message || 'Internal error' }, { status: 500 });
  }
}
