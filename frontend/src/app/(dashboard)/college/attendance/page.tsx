import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { canAccessAcdAcademicDesk, canWriteAttendanceCapture } from '@/lib/auth/role-policy';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';
import { AttendanceManager } from './attendance-manager';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDeskShell, getCadmDeskMeta } from '../college-desk-chrome';

export const dynamic = 'force-dynamic';

export default async function CollegeAttendancePage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || !canAccessAcdAcademicDesk(resolution.session.role)) {
    redirect('/access-denied?reason=forbidden');
  }

  if (!resolution.session.tenantId || !resolution.session.userId) {
    redirect('/access-denied?reason=forbidden');
  }

  let sessions: any[] = [];
  let serviceUnavailable = false;
  let serviceErrorMessage = '';

  try {
    const headers = resolution.session.collegeId
      ? { 'X-College-Id': resolution.session.collegeId }
      : undefined;
    const res = await fetchFromGateway('/api/v1/academics/attendance/sessions', {
      method: 'GET',
      headers,
    });

    if (res.ok) {
      const data = await res.json();
      const rawList = Array.isArray(data.data) ? data.data : Array.isArray(data) ? data : [];
      sessions = rawList.map((s: any) => ({
        id: s.id,
        session_date: s.sessionDate || s.attendanceDate || s.session_date,
        start_time: s.startTime || s.start_time,
        end_time: s.endTime || s.end_time,
        status: s.status,
        locked_at: s.lockedAt || s.locked_at,
        subject_name: s.subjectName || s.subject_name || 'Class Session',
        subject_code: s.subjectCode || s.subject_code || 'GEN',
        section_code: s.sectionCode || s.section_code || s.sectionName || 'Section A',
        faculty_name: s.facultyName || s.faculty_name || 'Assigned Instructor',
        total_records:
          Number(s.totalRecords || s.total_records || s.totalStudentsMarked || s.total_students_marked) || 0,
        present_count: Number(s.presentCount || s.present_count) || 0,
      }));
    } else {
      serviceUnavailable = true;
      serviceErrorMessage = `Attendance returned HTTP ${res.status}`;
    }
  } catch (err) {
    serviceUnavailable = true;
    serviceErrorMessage =
      err instanceof GatewayAuthError
        ? `Attendance unauthorized: ${err.message}`
        : 'ACD-06 Attendance Management service offline';
  }

  const desk = getCadmDeskMeta('attendance');

  return (
    <CollegeDeskShell data-testid="college-attendance-page">
      <DeskPageHeader
        title={desk.title}
        description="Monitor class attendance submissions, track shortage metrics, and inspect audited attendance records."
        data-testid="college-attendance-heading"
      />
      {serviceUnavailable && (
        <div
          className="mb-4 rounded-md border border-amber-300 bg-amber-50 p-3 text-xs text-amber-900"
          data-testid="college-attendance-unavailable"
        >
          {serviceErrorMessage}
        </div>
      )}
      <AttendanceManager
        sessions={sessions}
        canWriteCorrections={canWriteAttendanceCapture(resolution.session.role)}
      />
    </CollegeDeskShell>
  );
}
