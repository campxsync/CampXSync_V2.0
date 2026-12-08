import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

/** Desk access allowlist — feature keys still enforced by CADM-07 Java/IAM. */
const CADM07_ROLES = new Set(['college_admin', 'principal', 'hod', 'registrar', 'faculty']);

function rejectClientScope(searchParams: URLSearchParams): NextResponse | null {
  if (
    searchParams.has('collegeId') ||
    searchParams.has('college_id') ||
    searchParams.has('tenantId') ||
    searchParams.has('tenant_id') ||
    searchParams.has('departmentId') ||
    searchParams.has('department_id')
  ) {
    return NextResponse.json(
      {
        error: 'CADM07_CLIENT_SCOPE_REJECTED',
        message:
          'Client-supplied college, tenant or department identifiers are ignored. Scope comes only from verified identity.',
      },
      { status: 400 }
    );
  }
  return null;
}

export async function GET(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !CADM07_ROLES.has(role)) {
    return NextResponse.json(
      { error: 'CADM07_FORBIDDEN', message: 'You do not have access to Audit & Compliance.' },
      { status: 403 }
    );
  }

  const { searchParams } = new URL(req.url);
  const rejected = rejectClientScope(searchParams);
  if (rejected) return rejected;

  const view = searchParams.get('view') || 'overview';
  const page = searchParams.get('page') || '1';
  const pageSize = searchParams.get('pageSize') || '25';
  const action = searchParams.get('action') || '';
  const from = searchParams.get('from') || '';
  const to = searchParams.get('to') || '';
  const eventId = searchParams.get('eventId') || '';
  const controlId = searchParams.get('controlId') || '';
  const scenario = searchParams.get('scenario') || '';
  const activityCode = searchParams.get('activityCode') || '';
  const investigationRef = searchParams.get('investigationRef') || '';
  const remediationId = searchParams.get('remediationId') || '';
  const submissionId = searchParams.get('submissionId') || '';

  let path = '/api/v1/cadm/07/overview';
  switch (view) {
    case 'overview':
      path = '/api/v1/cadm/07/overview';
      break;
    case 'audit-search': {
      const qs = new URLSearchParams({ page, pageSize });
      if (action) qs.set('action', action);
      if (from) qs.set('from', from);
      if (to) qs.set('to', to);
      path = `/api/v1/cadm/07/audit/search?${qs.toString()}`;
      break;
    }
    case 'audit-detail':
      if (!eventId) {
        return NextResponse.json({ error: 'CADM07_BAD_REQUEST', message: 'eventId is required.' }, { status: 400 });
      }
      path = `/api/v1/cadm/07/audit/events/${encodeURIComponent(eventId)}`;
      break;
    case 'checklist': {
      const qs = new URLSearchParams({ page, pageSize });
      path = `/api/v1/cadm/07/controls?${qs.toString()}`;
      break;
    }
    case 'control-detail':
      if (!controlId) {
        return NextResponse.json({ error: 'CADM07_BAD_REQUEST', message: 'controlId is required.' }, { status: 400 });
      }
      path = `/api/v1/cadm/07/controls/${encodeURIComponent(controlId)}`;
      break;
    case 'history': {
      const qs = new URLSearchParams({ page, pageSize });
      if (from) qs.set('from', from);
      if (to) qs.set('to', to);
      if (activityCode) qs.set('activityCode', activityCode);
      path = `/api/v1/cadm/07/history?${qs.toString()}`;
      break;
    }
    case 'notes': {
      const qs = new URLSearchParams({ page, pageSize });
      if (investigationRef) qs.set('investigationRef', investigationRef);
      path = `/api/v1/cadm/07/notes?${qs.toString()}`;
      break;
    }
    case 'remediation-detail':
      if (!remediationId) {
        return NextResponse.json({ error: 'CADM07_BAD_REQUEST', message: 'remediationId is required.' }, { status: 400 });
      }
      path = `/api/v1/cadm/07/remediation/${encodeURIComponent(remediationId)}`;
      break;
    case 'synthetic-audit': {
      const qs = new URLSearchParams({ page, pageSize });
      if (scenario) qs.set('scenario', scenario);
      if (action) qs.set('action', action);
      if (from) qs.set('from', from);
      if (to) qs.set('to', to);
      path = `/api/v1/cadm/07/synthetic/audit/search?${qs.toString()}`;
      break;
    }
    case 'synthetic-audit-detail':
      if (!eventId) {
        return NextResponse.json({ error: 'CADM07_BAD_REQUEST', message: 'eventId is required.' }, { status: 400 });
      }
      path = `/api/v1/cadm/07/synthetic/audit/events/${encodeURIComponent(eventId)}`;
      break;
    case 'synthetic-checklist': {
      const qs = new URLSearchParams({ page, pageSize });
      if (scenario) qs.set('scenario', scenario);
      path = `/api/v1/cadm/07/synthetic/controls?${qs.toString()}`;
      break;
    }
    case 'synthetic-control-detail':
      if (!controlId) {
        return NextResponse.json({ error: 'CADM07_BAD_REQUEST', message: 'controlId is required.' }, { status: 400 });
      }
      path = `/api/v1/cadm/07/synthetic/controls/${encodeURIComponent(controlId)}`;
      break;
    default:
      return NextResponse.json({ error: 'CADM07_BAD_REQUEST', message: 'Unsupported view.' }, { status: 400 });
  }

  try {
    const res = await fetchFromGateway(path, { method: 'GET' });
    const data = await res.json().catch(() => ({}));
    return NextResponse.json(data, { status: res.status });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ error: 'CADM07_UNAUTHORIZED', message: err.message }, { status: err.status });
    }
    return NextResponse.json(
      { error: 'CADM07_GATEWAY_ERROR', message: 'Audit & Compliance service unavailable.' },
      { status: 503 }
    );
  }
}

export async function POST(req: NextRequest) {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);
  const role = resolution.success ? resolution.session.role : null;
  if (!resolution.success || !role || !CADM07_ROLES.has(role)) {
    return NextResponse.json(
      { error: 'CADM07_FORBIDDEN', message: 'You do not have access to Audit & Compliance.' },
      { status: 403 }
    );
  }

  const body = await req.json().catch(() => ({} as Record<string, unknown>));
  if (
    Object.prototype.hasOwnProperty.call(body, 'collegeId') ||
    Object.prototype.hasOwnProperty.call(body, 'college_id') ||
    Object.prototype.hasOwnProperty.call(body, 'tenantId') ||
    Object.prototype.hasOwnProperty.call(body, 'tenant_id') ||
    Object.prototype.hasOwnProperty.call(body, 'departmentId') ||
    Object.prototype.hasOwnProperty.call(body, 'department_id')
  ) {
    return NextResponse.json(
      {
        error: 'CADM07_CLIENT_SCOPE_REJECTED',
        message:
          'Client-supplied college, tenant or department identifiers are ignored. Scope comes only from verified identity.',
      },
      { status: 400 }
    );
  }

  const action = String(body.action || '');
  const payload =
    body.payload && typeof body.payload === 'object'
      ? (body.payload as Record<string, unknown>)
      : (body as Record<string, unknown>);
  // Strip BFF routing key from payload forwarded to Java
  const forward = { ...payload };
  delete forward.action;

  let path = '';
  let method: 'POST' | 'PUT' = 'POST';
  switch (action) {
    case 'evidence-submit':
      path = '/api/v1/cadm/07/evidence';
      break;
    case 'evidence-review':
      path = '/api/v1/cadm/07/evidence/review';
      break;
    case 'evidence-approve':
      path = '/api/v1/cadm/07/evidence/approve';
      break;
    case 'evidence-download': {
      const submissionId = String(forward.submissionId || body.submissionId || '');
      if (!submissionId) {
        return NextResponse.json({ error: 'CADM07_BAD_REQUEST', message: 'submissionId is required.' }, { status: 400 });
      }
      path = `/api/v1/cadm/07/evidence/${encodeURIComponent(submissionId)}/download`;
      break;
    }
    case 'export':
      path = '/api/v1/cadm/07/export';
      break;
    case 'remediation':
      path = '/api/v1/cadm/07/remediation';
      break;
    case 'remediation-transition': {
      const remediationId = String(forward.remediationId || body.remediationId || '');
      if (!remediationId) {
        return NextResponse.json({ error: 'CADM07_BAD_REQUEST', message: 'remediationId is required.' }, { status: 400 });
      }
      path = `/api/v1/cadm/07/remediation/${encodeURIComponent(remediationId)}/transition`;
      delete forward.remediationId;
      break;
    }
    case 'notes-create':
      path = '/api/v1/cadm/07/notes';
      break;
    case 'authority-grant':
      path = '/api/v1/cadm/07/authority/grants';
      break;
    case 'mutate-audit':
      method = 'PUT';
      path = `/api/v1/cadm/07/audit/events/${encodeURIComponent(String(body.eventId || 'unknown'))}`;
      break;
    default:
      return NextResponse.json({ error: 'CADM07_BAD_REQUEST', message: 'Unsupported action.' }, { status: 400 });
  }

  try {
    const res = await fetchFromGateway(path, {
      method,
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(forward),
    });
    const data = await res.json().catch(() => ({}));
    return NextResponse.json(data, { status: res.status });
  } catch (err) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ error: 'CADM07_UNAUTHORIZED', message: err.message }, { status: err.status });
    }
    return NextResponse.json(
      { error: 'CADM07_GATEWAY_ERROR', message: 'Audit & Compliance service unavailable.' },
      { status: 503 }
    );
  }
}
