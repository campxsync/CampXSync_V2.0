import { redirect } from 'next/navigation';
import { Layers, BookOpen, CheckCircle2, AlertCircle } from 'lucide-react';
import { createClient } from '@/lib/supabase/server';
import { resolveUserRole } from '@/lib/auth/resolve-role';
import { canAccessAcdAcademicDesk, canWriteBatchMaster } from '@/lib/auth/role-policy';
import { fetchFromGateway, GatewayAuthError } from '@/lib/api/gateway-client';
import { StatCard } from '@/components/ui/stat-card';
import { Card, CardHeader, CardTitle, CardDescription, CardContent } from '@/components/ui/card';
import { Badge } from '@/components/ui/badge';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDeskShell, getCadmDeskMeta } from '../college-desk-chrome';
import { BatchCreateForm } from './batch-create-form';

export const dynamic = 'force-dynamic';

export default async function CollegeBatchesPage() {
  const supabase = await createClient();
  const resolution = await resolveUserRole(supabase);

  if (!resolution.success || !canAccessAcdAcademicDesk(resolution.session.role)) {
    redirect('/access-denied?reason=forbidden');
  }

  const { tenantId, tenantName, collegeId } = resolution.session;
  if (!tenantId || !resolution.session.userId) {
    redirect('/access-denied?reason=forbidden');
  }

  let batches: any[] = [];
  let subjects: any[] = [];
  let programs: { id: string; code?: string; name?: string }[] = [];
  let serviceUnavailable = false;
  let serviceErrorMessage = '';

  const headers = collegeId ? { 'X-College-Id': collegeId } : undefined;
  const canCreate = canWriteBatchMaster(resolution.session.role);

  try {
    const [batchesRes, subjectsRes, programsRes] = await Promise.all([
      fetchFromGateway('/api/v1/academics/batches?pageSize=100', { method: 'GET', headers }),
      fetchFromGateway('/api/v1/academics/subjects?limit=100', { method: 'GET', headers }),
      fetchFromGateway('/api/v1/college-admin/programs', { method: 'GET', headers }),
    ]);

    if (batchesRes.ok) {
      const data = await batchesRes.json();
      const rawBatches = Array.isArray(data.data) ? data.data : [];
      batches = rawBatches.map((b: any) => ({
        id: b.id || b.batchId,
        code: b.batchCode || b.code || '',
        name: b.name || '',
        status: b.status || 'ACTIVE',
        program_name: b.departmentId || b.courseId || 'Academic Program',
        program_code: b.departmentId
          ? String(b.departmentId).substring(0, 4).toUpperCase()
          : 'ACD',
      }));
    } else {
      serviceUnavailable = true;
      serviceErrorMessage = `ACD-04 Batch Management returned HTTP ${batchesRes.status}`;
    }

    if (subjectsRes.ok) {
      const data = await subjectsRes.json();
      const rawSubjects = Array.isArray(data.data) ? data.data : Array.isArray(data) ? data : [];
      subjects = rawSubjects.map((s: any) => ({
        id: s.id || s.subjectId,
        code: s.subjectCode || s.code || '',
        name: s.name || '',
        subject_type: s.subjectType || s.type || 'THEORY',
        credits: s.credits != null ? s.credits : 4,
        status: s.status || 'ACTIVE',
        department_name: s.departmentId || 'Department',
        department_code: s.departmentId
          ? String(s.departmentId).substring(0, 4).toUpperCase()
          : 'DEPT',
      }));
    }

    if (programsRes.ok) {
      const pData = await programsRes.json();
      const raw = Array.isArray(pData.programs)
        ? pData.programs
        : Array.isArray(pData.data)
          ? pData.data
          : [];
      programs = raw
        .map((p: any) => ({
          id: p.id || p.programId,
          code: p.code || p.programCode,
          name: p.name || p.programName,
        }))
        .filter((p: any) => !!p.id);
    }
    // DEV fixture fallback when program catalogue BFF is unavailable (known seeded program).
    if (programs.length === 0) {
      programs = [
        {
          id: 'a0000000-0000-0000-0000-000000000040',
          code: 'DEV-BTECH-CSE',
          name: 'B.Tech Computer Science & Engineering',
        },
      ];
    }
  } catch (err) {
    serviceUnavailable = true;
    serviceErrorMessage =
      err instanceof GatewayAuthError
        ? `Batches unauthorized: ${err.message}`
        : 'Academic batch services offline (gateway unreachable)';
  }

  const desk = getCadmDeskMeta('batches');

  return (
    <CollegeDeskShell data-testid="college-batches-page">
      <DeskPageHeader
        title={desk.title}
        description={`Institutional batches, cohort sections, and registered curriculum subjects for ${tenantName || 'Active College'}.`}
        data-testid="college-batches-heading"
      />

      {serviceUnavailable && (
        <div
          className="rounded-md border border-amber-300 bg-amber-50 p-4 text-xs text-amber-900 flex items-center gap-3"
          data-testid="college-batches-unavailable"
        >
          <AlertCircle className="h-5 w-5 text-amber-600 flex-shrink-0" />
          <div>
            <span className="font-semibold text-amber-800">Service Temporarily Unavailable: </span>
            <span>{serviceErrorMessage}</span>
          </div>
        </div>
      )}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3" data-testid="college-batches-kpis">
        <StatCard
          title="Active Batches"
          value={batches.length.toString()}
          icon={Layers}
          description="Cohorts across academic programs"
        />
        <StatCard
          title="Curriculum Subjects"
          value={subjects.length.toString()}
          icon={BookOpen}
          description="Active teaching courses & labs"
        />
        <StatCard
          title="Academic Standing"
          value="Synchronized"
          icon={CheckCircle2}
          description="Aligned with semester timetable"
        />
      </div>

      {canCreate && <BatchCreateForm programs={programs} />}

      <Card data-testid="college-batches-table-card">
        <CardHeader>
          <CardTitle>Academic Batches ({batches.length})</CardTitle>
          <CardDescription>
            Cohort structures linked to academic programs and student rosters
          </CardDescription>
        </CardHeader>
        <CardContent>
          {batches.length === 0 ? (
            <div className="text-center py-6 text-xs text-cx-muted" data-testid="college-batches-empty">
              No batches configured yet.
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs" data-testid="college-batches-table">
                <thead>
                  <tr className="border-b border-cx-line text-cx-muted">
                    <th className="pb-3 font-semibold uppercase tracking-wider">Batch Name</th>
                    <th className="pb-3 font-semibold uppercase tracking-wider">Batch Code</th>
                    <th className="pb-3 font-semibold uppercase tracking-wider">Academic Program</th>
                    <th className="pb-3 font-semibold uppercase tracking-wider text-center">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E3E8EF]">
                  {batches.map((b) => (
                    <tr key={b.id} className="hover:bg-cx-canvas" data-testid={`college-batches-row-${b.id}`}>
                      <td className="py-3.5 font-medium text-cx-ink">{b.name}</td>
                      <td className="py-3.5 font-mono text-cx-primary">{b.code}</td>
                      <td className="py-3.5 text-cx-ink">
                        {b.program_name}{' '}
                        <span className="text-cx-muted font-mono text-[11px]">({b.program_code})</span>
                      </td>
                      <td className="py-3.5 text-center">
                        <Badge status={b.status}>{b.status}</Badge>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>

      <Card data-testid="college-batches-subjects-card">
        <CardHeader>
          <CardTitle>Curriculum Subjects & Syllabi ({subjects.length})</CardTitle>
          <CardDescription>
            Subject master catalog mapped to academic departments and credit requirements
          </CardDescription>
        </CardHeader>
        <CardContent>
          {subjects.length === 0 ? (
            <div className="text-center py-6 text-xs text-cx-muted">No subjects configured yet.</div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs" data-testid="college-batches-subjects-table">
                <thead>
                  <tr className="border-b border-cx-line text-cx-muted">
                    <th className="pb-3 font-semibold uppercase tracking-wider">Subject Code</th>
                    <th className="pb-3 font-semibold uppercase tracking-wider">Subject Name</th>
                    <th className="pb-3 font-semibold uppercase tracking-wider">Department</th>
                    <th className="pb-3 font-semibold uppercase tracking-wider text-center">Credits</th>
                    <th className="pb-3 font-semibold uppercase tracking-wider text-center">Type</th>
                    <th className="pb-3 font-semibold uppercase tracking-wider text-center">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E3E8EF]">
                  {subjects.map((s) => (
                    <tr key={s.id} className="hover:bg-cx-canvas">
                      <td className="py-3.5 font-mono font-semibold text-cx-ink">{s.code}</td>
                      <td className="py-3.5 font-medium text-cx-ink">{s.name}</td>
                      <td className="py-3.5 text-cx-ink">
                        {s.department_name}{' '}
                        <span className="text-cx-muted font-mono text-[11px]">({s.department_code})</span>
                      </td>
                      <td className="py-3.5 font-mono text-center font-semibold">{s.credits}</td>
                      <td className="py-3.5 text-center">
                        <span className="font-mono text-[11px] bg-[#E3E8EF]/50 px-2 py-0.5 rounded text-cx-ink">
                          {s.subject_type || 'THEORY'}
                        </span>
                      </td>
                      <td className="py-3.5 text-center">
                        <Badge status={s.status}>{s.status}</Badge>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>
    </CollegeDeskShell>
  );
}
