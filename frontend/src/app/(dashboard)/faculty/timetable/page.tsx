import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';
import { Card, CardHeader, CardTitle, CardDescription, CardContent } from '@/components/ui/card';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { EmptyState } from '@/components/ui/empty-state';

export const dynamic = 'force-dynamic';

interface FacultyTimetableEntry {
  id: string;
  timetableId: string;
  timetableName: string;
  timetableVersionId: string;
  versionNo: number;
  dayOfWeek: number;
  startTime: string;
  endTime: string;
  entryType: string;
  sectionId?: string | null;
  sectionCode?: string | null;
  batchName?: string | null;
  subjectId?: string | null;
  subjectCode?: string | null;
  subjectName?: string | null;
  slotCode?: string | null;
  slotLabel?: string | null;
}

const DAY_NAMES: Record<number, string> = {
  1: 'Monday',
  2: 'Tuesday',
  3: 'Wednesday',
  4: 'Thursday',
  5: 'Friday',
  6: 'Saturday',
  7: 'Sunday',
};

const AVAILABILITY_NOTICE =
  'Assignments are shown as recorded in the timetable. They are not checked against faculty availability.';

export default async function FacultyTimetablePage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || (resolution.session.role !== 'faculty' && resolution.session.role !== 'college_admin')) {
    redirect('/access-denied?reason=forbidden');
  }

  let viewState: 'ASSIGNED' | 'EMPTY' | 'UNAVAILABLE' = 'EMPTY';
  let entries: FacultyTimetableEntry[] = [];
  let serviceUnavailable = false;
  let accessDenied = false;

  try {
    const { data: sessionData } = await supabase.auth.getSession();
    const token = sessionData.session?.access_token;
    if (!token) {
      accessDenied = true;
    } else {
      const res = await fetchFromGateway('/api/v1/academics/timetables/faculty/my', {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (res.status === 401 || res.status === 403) {
        accessDenied = true;
      } else if (!res.ok) {
        serviceUnavailable = true;
      } else {
        const payload = (await res.json()) as {
          success?: boolean;
          data?: {
            state?: 'ASSIGNED' | 'EMPTY' | 'UNAVAILABLE';
            entries?: FacultyTimetableEntry[];
          };
        };
        const data = payload?.data;
        entries = Array.isArray(data?.entries) ? data.entries : [];
        if (data?.state === 'UNAVAILABLE') {
          viewState = 'UNAVAILABLE';
        } else if (entries.length > 0 || data?.state === 'ASSIGNED') {
          viewState = 'ASSIGNED';
        } else {
          viewState = 'EMPTY';
        }
      }
    }
  } catch (err) {
    if (err instanceof GatewayAuthError && (err.status === 401 || err.status === 403)) {
      accessDenied = true;
    } else {
      serviceUnavailable = true;
    }
  }

  const daysWithEntries = [1, 2, 3, 4, 5, 6, 7].filter((d) => entries.some((e) => e.dayOfWeek === d));

  return (
    <div className="space-y-6" data-testid="faculty-timetable-page">
      <DeskPageHeader
        eyebrow="Faculty Portal · Timetable"
        title="My Weekly Teaching Schedule"
        description="Read-only view of your published timetable assignments."
        badge="Read-Only"
      />

      <div
        className="rounded-md border border-slate-200 bg-slate-50 p-3 text-sm text-slate-700"
        data-testid="faculty-timetable-availability-notice"
      >
        {AVAILABILITY_NOTICE}
      </div>

      {accessDenied ? (
        <Card data-testid="faculty-timetable-access-denied">
          <CardHeader>
            <CardTitle>Access Denied</CardTitle>
            <CardDescription>You do not have permission to view this timetable.</CardDescription>
          </CardHeader>
        </Card>
      ) : serviceUnavailable ? (
        <Card data-testid="faculty-timetable-unavailable">
          <CardHeader>
            <CardTitle>Timetable Service Unavailable</CardTitle>
            <CardDescription>
              The timetable service is currently unreachable. Please try again shortly.
            </CardDescription>
          </CardHeader>
        </Card>
      ) : viewState === 'UNAVAILABLE' ? (
        <Card data-testid="faculty-timetable-not-recorded">
          <CardContent className="pt-6">
            <EmptyState
              title="Timetable Not Available Yet"
              description="Your timetable is not available yet because faculty assignments are not recorded for this college."
            />
          </CardContent>
        </Card>
      ) : entries.length === 0 ? (
        <Card data-testid="faculty-timetable-empty">
          <CardContent className="pt-6">
            <EmptyState
              title="No Classes Assigned"
              description="No classes are assigned to you in the published timetable."
            />
          </CardContent>
        </Card>
      ) : (
        <div className="space-y-4" data-testid="faculty-timetable-grid">
          {daysWithEntries.map((day) => {
            const dayEntries = entries.filter((e) => e.dayOfWeek === day);
            return (
              <Card key={day} data-testid={`faculty-timetable-day-${day}`}>
                <CardHeader className="pb-2">
                  <CardTitle className="text-base">{DAY_NAMES[day] || `Day ${day}`}</CardTitle>
                </CardHeader>
                <CardContent>
                  <div className="divide-y divide-slate-100">
                    {dayEntries.map((entry) => (
                      <div
                        key={entry.id}
                        className="flex flex-wrap items-center justify-between gap-2 py-2 text-sm"
                        data-testid="faculty-timetable-entry"
                      >
                        <div>
                          <span className="font-medium text-slate-900">
                            {entry.subjectCode ? `${entry.subjectCode} — ` : ''}
                            {entry.subjectName || 'Assigned Class'}
                          </span>
                          <span className="ml-2 text-xs text-slate-500">
                            {entry.batchName || entry.sectionCode || 'Section'} · {entry.entryType}
                          </span>
                        </div>
                        <div className="text-xs font-mono text-slate-600">
                          {entry.slotLabel ? `${entry.slotLabel} · ` : ''}
                          {entry.startTime.slice(0, 5)} – {entry.endTime.slice(0, 5)}
                        </div>
                      </div>
                    ))}
                  </div>
                </CardContent>
              </Card>
            );
          })}
        </div>
      )}
    </div>
  );
}
