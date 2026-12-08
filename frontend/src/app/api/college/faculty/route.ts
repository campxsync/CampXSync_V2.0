import { NextRequest, NextResponse } from 'next/server';
import { z } from 'zod';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

const CreateFacultySchema = z.object({
  firstName: z.string().min(1, 'First name is required').max(50),
  lastName: z.string().min(1, 'Last name is required').max(50),
  email: z.string().email('Valid email address is required'),
  employeeNo: z.string().min(2, 'Employee ID is required').max(30),
  departmentId: z.string().uuid('Valid department ID is required'),
  employmentType: z.enum(['PERMANENT', 'CONTRACT', 'VISITING', 'PART_TIME', 'INTERN', 'DEPUTATION']).default('PERMANENT'),
});

const DeleteFacultySchema = z.object({
  id: z.string().uuid('Valid employee ID is required'),
});

export async function GET() {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);
    const roleStr = resolution.success ? (resolution.session.role as string) : '';
    if (!resolution.success || !['college_admin', 'hr_manager', 'hr_officer', 'principal', 'hod'].includes(roleStr)) {
      return NextResponse.json({ title: 'Forbidden', status: 403, detail: 'Not authorized to inspect faculty directory.' }, { status: 403 });
    }

    const gwRes = await fetchFromGateway('/api/v1/hrm/01/directory?limit=100', { method: 'GET' });
    const data = (await gwRes.json().catch(() => ({}))) as { items?: any[]; detail?: string };
    if (!gwRes.ok) {
      return NextResponse.json(data, { status: gwRes.status });
    }
    const faculty = (data?.items || []).map((e: any) => ({
      id: e.employeeId,
      employee_no: e.employeeNo,
      employment_type: e.employmentType || 'PERMANENT',
      status: e.status,
      department_id: e.departmentId,
      department_name: e.departmentName,
      display_name: e.displayName || 'Unnamed Faculty',
      primary_email: e.officialEmail || 'No Email',
    }));
    return NextResponse.json({ success: true, source: 'HRM-01', faculty });
  } catch (err: any) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ title: 'Unauthorized', status: err.status, detail: err.message }, { status: err.status });
    }
    return NextResponse.json({ title: 'Service Unavailable', status: 503, detail: err?.message || 'HRM-01 unavailable.' }, { status: 503 });
  }
}

export async function POST(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);
    if (!resolution.success) {
      return NextResponse.json({ title: 'Unauthorized', status: 401, detail: 'Authentication required.' }, { status: 401 });
    }
    const body = await req.json();
    const parsed = CreateFacultySchema.safeParse(body);
    if (!parsed.success) {
      return NextResponse.json(
        { title: 'Validation Failed', status: 400, detail: parsed.error.errors.map((e) => `${e.path.join('.')}: ${e.message}`).join(', ') },
        { status: 400 }
      );
    }

    const gwRes = await fetchFromGateway('/api/v1/hrm/01/employees', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        firstName: parsed.data.firstName,
        lastName: parsed.data.lastName,
        officialEmail: parsed.data.email,
        employeeNo: parsed.data.employeeNo,
        departmentId: parsed.data.departmentId,
        employmentType: parsed.data.employmentType,
        staffCategory: 'TEACHING',
      }),
    });
    const created = await gwRes.json().catch(() => ({}));
    if (!gwRes.ok) {
      return NextResponse.json(created, { status: gwRes.status });
    }
    return NextResponse.json({ success: true, employee: created, faculty: created }, { status: 201 });
  } catch (err: any) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ title: 'Unauthorized', status: err.status, detail: err.message }, { status: err.status });
    }
    return NextResponse.json({ title: 'HRM-01 Error', status: 503, detail: err?.message || 'Unable to register faculty.' }, { status: 503 });
  }
}

export async function DELETE(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);
    if (!resolution.success) {
      return NextResponse.json({ title: 'Unauthorized', status: 401, detail: 'Authentication required.' }, { status: 401 });
    }
    const body = await req.json();
    const parsed = DeleteFacultySchema.safeParse(body);
    if (!parsed.success) {
      return NextResponse.json({ title: 'Validation Failed', status: 400, detail: 'Valid employee ID is required.' }, { status: 400 });
    }

    const gwRes = await fetchFromGateway(`/api/v1/hrm/01/employees/${parsed.data.id}`, { method: 'DELETE' });
    const res = await gwRes.json().catch(() => ({}));
    if (!gwRes.ok) {
      return NextResponse.json(res, { status: gwRes.status });
    }
    return NextResponse.json({ success: true, result: res });
  } catch (err: any) {
    if (err instanceof GatewayAuthError) {
      return NextResponse.json({ title: 'Unauthorized', status: err.status, detail: err.message }, { status: err.status });
    }
    return NextResponse.json({ title: 'HRM-01 Error', status: 503, detail: err?.message || 'Unable to deactivate faculty.' }, { status: 503 });
  }
}
