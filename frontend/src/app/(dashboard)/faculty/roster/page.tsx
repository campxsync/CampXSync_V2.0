'use client';

import { useEffect, useState } from 'react';
import { ListChecks, Users } from 'lucide-react';
import { DeskPageHeader } from '@/components/ui/desk-page-header';

type SectionRoster = {
  sectionId: string;
  courseCode: string;
  capacity: number;
  enrolledCount: number;
  studentIds: string[];
};

export default function FacultyRosterPage() {
  const [sections, setSections] = useState<SectionRoster[]>([]);
  const [error, setError] = useState('');

  useEffect(() => {
    void (async () => {
      const res = await fetch('/api/faculty/enrollment', { cache: 'no-store' });
      const text = await res.text();
      if (!res.ok) {
        setError(text);
        return;
      }
      const json = JSON.parse(text);
      setSections(json.sections || []);
    })();
  }, []);

  return (
    <main className="mx-auto max-w-3xl space-y-6 p-6" data-testid="faculty-roster-desk">
      <DeskPageHeader
        eyebrow="Faculty Portal · Roster"
        title="My section rosters"
        titleTestId="faculty-roster-heading"
        description="Students enrolled in the sections assigned to you. Other faculty sections stay hidden."
        badge="Scoped view"
      />
      {sections.length === 0 && !error ? (
        <div
          className="rounded-2xl border border-dashed border-slate-200 bg-slate-50/60 p-8 text-center"
          data-testid="faculty-roster-empty"
        >
          <ListChecks className="mx-auto mb-2 h-8 w-8 text-slate-300" />
          <p className="text-sm text-slate-600">No sections are assigned to you yet.</p>
        </div>
      ) : null}
      <ul className="space-y-4" data-testid="faculty-roster-list">
        {sections.map((section) => (
          <li
            key={section.sectionId}
            className="rounded-2xl border border-slate-200/80 bg-white/90 p-5 shadow-sm backdrop-blur-sm"
            data-testid={`faculty-roster-section-${section.sectionId}`}
          >
            <div className="mb-2 flex items-center gap-2">
              <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-cx-primary/10 text-cx-primary">
                <Users className="h-4 w-4" />
              </div>
              <p className="text-sm font-semibold text-cx-ink">
                {section.courseCode} · {section.enrolledCount} of {section.capacity} seats filled
              </p>
            </div>
            {section.studentIds.length === 0 ? (
              <p className="mt-2 text-sm text-[#475569]">No students are enrolled in this section.</p>
            ) : (
              <ul className="mt-2 space-y-1 text-sm text-cx-ink">
                {section.studentIds.map((studentId) => (
                  <li key={studentId} data-testid={`faculty-roster-student-${studentId}`}>
                    Student {studentId.slice(0, 8)}…
                  </li>
                ))}
              </ul>
            )}
          </li>
        ))}
      </ul>
      {error ? (
        <pre
          className="overflow-auto rounded-2xl border border-red-200 bg-red-50 p-4 text-xs text-red-800"
          data-testid="faculty-roster-error"
        >
          {error}
        </pre>
      ) : null}
    </main>
  );
}
