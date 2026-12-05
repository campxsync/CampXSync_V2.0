import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { canViewAttendanceDesk } from '@/lib/auth/role-policy';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';

export const dynamic = 'force-dynamic';

function escapeCsvField(val: unknown): string {
  if (val === null || val === undefined) return '""';
  let str = String(val).trim();
  if (/^[=+@-]/.test(str)) {
    str = `'${str}`;
  }
  str = str.replace(/"/g, '""');
  return `"${str}"`;
}

/**
 * ACD-06 attendance cumulative report BFF — Gateway JWT forward only (no `@/lib/db`).
 */
export async function GET(req: NextRequest) {
  try {
    const supabase = await createClient();
    const resolution = await resolveUserRole(supabase);

    if (!resolution.success || !canViewAttendanceDesk(resolution.session.role)) {
      return NextResponse.json(
        {
          type: 'https://campxsync.edu/errors/forbidden',
          title: 'Forbidden',
          status: 403,
          detail: 'Unauthorized: insufficient privileges to view attendance reports (matrix ACD-08).',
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
      ? `/api/v1/academics/attendance/report?${qs}`
      : '/api/v1/academics/attendance/report';
    const headers = resolution.session.collegeId
      ? { 'X-College-Id': resolution.session.collegeId }
      : undefined;

    const gatewayResponse = await fetchFromGateway(path, { method: 'GET', headers });
    const data = await gatewayResponse.json();

    if (!gatewayResponse.ok) {
      return NextResponse.json(data, { status: gatewayResponse.status });
    }

    // Relational report returns desk shape at top level; legacy envelope nests under data.
    const payload =
      data && typeof data === 'object' && data.data && data.data.students
        ? { success: true, ...data.data }
        : data;

    const format = url.searchParams.get('format') || 'json';
    if (format === 'csv') {
      const students = Array.isArray(payload.students) ? payload.students : [];
      const csvHeader = [
        'Enrollment No',
        'Student Name',
        'Email',
        'Program',
        'Total Sessions',
        'Attended Sessions',
        'Absent Sessions',
        'Leave Sessions',
        'Attendance %',
        'Shortage Status',
      ].join(',');

      const csvRows = students.map((s: any) =>
        [
          escapeCsvField(s.enrollmentNo),
          escapeCsvField(s.studentName),
          escapeCsvField(s.primaryEmail),
          escapeCsvField(`${s.programCode} - ${s.programName}`),
          escapeCsvField(s.totalSessions),
          escapeCsvField(s.attendedSessions),
          escapeCsvField(s.absentSessions),
          escapeCsvField(s.leaveSessions),
          escapeCsvField(`${s.attendancePercentage}%`),
          escapeCsvField(s.hasShortage ? 'SHORTAGE (<75%)' : 'REGULAR'),
        ].join(',')
      );

      const csvContent = [csvHeader, ...csvRows].join('\r\n');
      return new NextResponse(csvContent, {
        status: 200,
        headers: {
          'Content-Type': 'text/csv; charset=utf-8',
          'Content-Disposition': `attachment; filename="attendance-report-${new Date().toISOString().split('T')[0]}.csv"`,
          'Cache-Control': 'no-store',
        },
      });
    }

    return NextResponse.json(payload, { status: 200 });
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
    console.error('GET /api/college/attendance/report error:', err);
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
