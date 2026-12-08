import { redirect } from 'next/navigation';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { Card, CardHeader, CardTitle, CardDescription, CardContent } from '@/components/ui/card';
import { DeskPageHeader } from '@/components/ui/desk-page-header';

export const dynamic = 'force-dynamic';

export default async function FacultyTimetablePage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || (resolution.session.role !== 'faculty' && resolution.session.role !== 'college_admin')) {
    redirect('/access-denied?reason=forbidden');
  }

  return (
    <div className="space-y-6" data-testid="faculty-timetable-page">
      <DeskPageHeader
        eyebrow="Faculty Portal · Timetable"
        title="My Weekly Teaching Schedule"
        description="Faculty timetable visibility status."
        badge="Parked in V1"
      />
      <Card>
        <CardHeader>
          <CardTitle>Timetable Not Available</CardTitle>
          <CardDescription>CADM-09 V1 release scope notice</CardDescription>
        </CardHeader>
        <CardContent>
          <p className="text-sm text-slate-700" data-testid="faculty-timetable-neutral-notice">
            Faculty timetable view is not available in this release
          </p>
        </CardContent>
      </Card>
    </div>
  );
}
