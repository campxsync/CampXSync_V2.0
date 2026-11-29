import { redirect } from 'next/navigation';
import { Calendar, Clock, MapPin, BookOpen, Users, CalendarCheck2 } from 'lucide-react';
import Link from 'next/link';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { StatCard } from '@/components/ui/stat-card';
import { Card, CardHeader, CardTitle, CardDescription, CardContent } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { DeskPageHeader } from '@/components/ui/desk-page-header';

export const dynamic = 'force-dynamic';

const GATEWAY_BASE_URL = process.env.API_GATEWAY_URL || process.env.NEXT_PUBLIC_GATEWAY_URL || 'http://localhost:8080';

export default async function FacultyTimetablePage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || (resolution.session.role !== 'faculty' && resolution.session.role !== 'college_admin')) {
    redirect('/access-denied?reason=forbidden');
  }

  const { tenantId, displayName, userId } = resolution.session;
  if (!tenantId) {
    redirect('/access-denied?reason=forbidden');
  }

  let entries: any[] = [];
  try {
    const gatewayUrl = new URL('/api/v1/academics/analytics/dashboard', GATEWAY_BASE_URL);
    gatewayUrl.searchParams.set('role', 'FACULTY');

    const headers: Record<string, string> = {
      'Accept': 'application/json',
      'X-User-Id': userId || '00000000-0000-0000-0000-000000000001',
      'X-Tenant-Id': tenantId,
      'X-User-Role': 'FACULTY',
    };
    if (resolution.session.collegeId) {
      headers['X-College-Id'] = resolution.session.collegeId;
    }

    const res = await fetch(gatewayUrl.toString(), {
      method: 'GET',
      headers,
      cache: 'no-store',
    });

    if (res.ok) {
      const data = await res.json();
      const slots = Array.isArray(data.allSlots) ? data.allSlots : (Array.isArray(data.todaySlots) ? data.todaySlots : []);
      entries = slots.map((s: any) => ({
        id: s.id,
        day_of_week: s.dayOfWeek || s.day_of_week,
        start_time: s.startTime || s.start_time,
        end_time: s.endTime || s.end_time,
        subject_name: s.subjectName || s.subject_name,
        subject_code: s.subjectCode || s.subject_code,
        section_name: s.sectionName || s.section_name,
      }));
    }
  } catch (err) {
    console.error('Failed to query faculty timetable via API gateway:', err);
  }

  const days = [
    { dayNumber: 1, name: 'Monday' },
    { dayNumber: 2, name: 'Tuesday' },
    { dayNumber: 3, name: 'Wednesday' },
    { dayNumber: 4, name: 'Thursday' },
    { dayNumber: 5, name: 'Friday' },
  ];

  return (
    <div className="space-y-6">
      <DeskPageHeader
        eyebrow="Faculty Portal · Timetable"
        title="My Weekly Teaching Schedule"
        description={`Weekly academic timetable and scheduled lecture slots for ${displayName}.`}
        badge="Weekly matrix"
        actions={
          <Link href="/faculty/attendance">
            <Button variant="primary" size="sm">
              <CalendarCheck2 className="mr-1.5 h-4 w-4" />
              Mark Today&apos;s Attendance
            </Button>
          </Link>
        }
      />

      {/* KPI Stats */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <StatCard
          title="Weekly Teaching Hours"
          value={`${entries.length * 2} Hours`}
          icon={Clock}
          description="Institutional allocated load"
        />
        <StatCard
          title="Scheduled Lectures"
          value={`${entries.length} Periods`}
          icon={Calendar}
          description="Curriculum timetable periods"
        />
        <StatCard
          title="Assigned Cohorts"
          value="2 Sections"
          icon={Users}
          description="Undergraduate semester cohorts"
        />
      </div>

      {/* Weekly Schedule Days */}
      <div className="space-y-4">
        {days.map((day) => {
          const dayEntries = entries.filter((e) => e.day_of_week === day.dayNumber);

          return (
            <Card
              key={day.dayNumber}
              className="overflow-hidden rounded-2xl border-slate-200/80 bg-white/90 shadow-sm backdrop-blur-sm"
            >
              <CardHeader className="border-b border-slate-100 bg-slate-50/80 py-3.5">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <Calendar className="h-4 w-4 text-cx-primary" />
                    <CardTitle className="text-sm font-bold text-cx-ink">{day.name}</CardTitle>
                  </div>
                  <span className="text-[11px] font-mono font-medium text-cx-muted">
                    {dayEntries.length} {dayEntries.length === 1 ? 'class' : 'classes'}
                  </span>
                </div>
              </CardHeader>
              <CardContent className="pt-4">
                {dayEntries.length === 0 ? (
                  <p className="text-xs text-cx-muted italic py-2">No lectures scheduled for {day.name}.</p>
                ) : (
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                    {dayEntries.map((e) => (
                      <div
                        key={e.id}
                        className="flex flex-col justify-between rounded-xl border border-slate-200/80 bg-slate-50/50 p-3.5 transition-all hover:border-cx-primary/40 hover:bg-white hover:shadow-sm"
                      >
                        <div className="flex items-start justify-between gap-2">
                          <div>
                            <div className="flex items-center gap-1.5">
                              <span className="font-mono text-xs font-bold text-cx-primary">{e.subject_code}</span>
                              <span className="text-xs font-semibold text-cx-ink line-clamp-1">{e.subject_name}</span>
                            </div>
                            <p className="text-[11px] text-cx-muted mt-1">
                              Section: <span className="font-semibold text-cx-ink">{e.section_name || 'General'}</span>
                            </p>
                          </div>
                          <Badge status="ACTIVE">Scheduled</Badge>
                        </div>

                        <div className="flex items-center justify-between border-t border-cx-line/60 pt-2.5 mt-3 text-[11px] text-cx-muted">
                          <div className="flex items-center gap-1 font-mono">
                            <Clock className="h-3.5 w-3.5 text-cx-primary" />
                            <span>{e.start_time?.slice(0, 5)} - {e.end_time?.slice(0, 5)}</span>
                          </div>
                          <div className="flex items-center gap-1">
                            <MapPin className="h-3.5 w-3.5 text-cx-muted" />
                            <span>{e.room_number || 'Room 301'}</span>
                          </div>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </CardContent>
            </Card>
          );
        })}
      </div>
    </div>
  );
}
