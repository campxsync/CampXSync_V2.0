'use client';

import { useState, useTransition } from 'react';
import { AlertCircle, Plus, Search } from 'lucide-react';

export type CourseRow = {
  id: string;
  code: string;
  name: string;
  department: string;
  credits: number | string;
  status: string;
  updatedAt?: string;
};

export function CoursesManager({
  initialCourses,
  serviceUnavailable,
  serviceErrorMessage,
}: {
  initialCourses: CourseRow[];
  serviceUnavailable?: boolean;
  serviceErrorMessage?: string;
}) {
  const [courses, setCourses] = useState(initialCourses);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [denied, setDenied] = useState(false);
  const [showCreate, setShowCreate] = useState(false);
  const [code, setCode] = useState('');
  const [name, setName] = useState('');
  const [pending, startTransition] = useTransition();

  const filtered = courses.filter((c) => {
    const q = query.trim().toLowerCase();
    const matchesQ =
      !q ||
      c.code.toLowerCase().includes(q) ||
      c.name.toLowerCase().includes(q) ||
      c.department.toLowerCase().includes(q);
    const matchesStatus = !statusFilter || c.status.toUpperCase() === statusFilter;
    return matchesQ && matchesStatus;
  });

  function refresh() {
    startTransition(async () => {
      setError(null);
      setDenied(false);
      const res = await fetch('/api/college/courses', { cache: 'no-store' });
      if (res.status === 403) {
        setDenied(true);
        return;
      }
      if (!res.ok) {
        setError('Unable to refresh courses from the academic service.');
        return;
      }
      const data = await res.json();
      const raw = Array.isArray(data.data) ? data.data : Array.isArray(data) ? data : [];
      setCourses(
        raw.map((c: Record<string, unknown>) => ({
          id: String(c.id || ''),
          code: String(c.courseCode || c.code || ''),
          name: String(c.courseName || c.name || ''),
          department: String(c.departmentId || c.department_name || '—'),
          credits: (c.totalCredits as number) ?? (c.credits as number) ?? '—',
          status: String(c.status || 'DRAFT'),
          updatedAt: c.updatedAt ? String(c.updatedAt) : undefined,
        }))
      );
    });
  }

  function createCourse() {
    startTransition(async () => {
      setError(null);
      setDenied(false);
      const res = await fetch('/api/college/courses', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ courseCode: code.trim(), courseName: name.trim() }),
      });
      if (res.status === 403) {
        setDenied(true);
        return;
      }
      if (!res.ok) {
        const body = await res.json().catch(() => ({}));
        setError(body.detail || body.title || 'Create course failed.');
        return;
      }
      setShowCreate(false);
      setCode('');
      setName('');
      refresh();
    });
  }

  return (
    <div className="space-y-4" data-testid="college-courses-manager">
      {serviceUnavailable && (
        <div className="flex items-center gap-3 rounded-md border border-amber-300 bg-amber-50 p-4 text-xs text-amber-900">
          <AlertCircle className="h-5 w-5 shrink-0 text-amber-600" />
          <span>{serviceErrorMessage || 'Course Management service unavailable.'}</span>
        </div>
      )}
      {denied && (
        <div
          className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800"
          data-testid="college-courses-denied"
        >
          You do not have permission to modify courses.
        </div>
      )}
      {error && (
        <div className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800" role="alert">
          {error}
        </div>
      )}

      <div className="flex flex-wrap items-center gap-3">
        <div className="relative min-w-[16rem] flex-1">
          <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
          <input
            data-testid="college-courses-search"
            className="w-full rounded-md border border-slate-200 bg-white py-2 pl-9 pr-3 text-sm outline-none focus:border-blue-600"
            placeholder="Search code, name, department"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
          />
        </div>
        {(['DRAFT', 'ACTIVE', 'ARCHIVED'] as const).map((s) => (
          <button
            key={s}
            type="button"
            onClick={() => setStatusFilter(statusFilter === s ? null : s)}
            className={`rounded-full border px-3 py-1 text-xs ${
              statusFilter === s
                ? 'border-blue-700 bg-blue-50 text-blue-800'
                : 'border-slate-200 bg-white text-slate-600'
            }`}
          >
            {s}
          </button>
        ))}
        <button
          type="button"
          data-testid="college-courses-create"
          onClick={() => setShowCreate(true)}
          className="inline-flex items-center gap-2 rounded-md bg-[#0057c3] px-3 py-2 text-sm font-medium text-white hover:bg-[#004199]"
        >
          <Plus className="h-4 w-4" />
          Create course
        </button>
      </div>

      {showCreate && (
        <div className="space-y-3 rounded-xl border border-slate-200 bg-white p-4">
          <h3 className="text-sm font-semibold text-slate-900">New course</h3>
          <div className="grid gap-3 sm:grid-cols-2">
            <input
              className="rounded-md border border-slate-200 px-3 py-2 text-sm"
              placeholder="Course code"
              value={code}
              onChange={(e) => setCode(e.target.value)}
              data-testid="college-courses-create-code"
            />
            <input
              className="rounded-md border border-slate-200 px-3 py-2 text-sm"
              placeholder="Course name"
              value={name}
              onChange={(e) => setName(e.target.value)}
              data-testid="college-courses-create-name"
            />
          </div>
          <div className="flex gap-2">
            <button
              type="button"
              disabled={pending || !code.trim() || !name.trim()}
              onClick={createCourse}
              className="rounded-md bg-[#0057c3] px-3 py-2 text-sm text-white disabled:opacity-50"
            >
              Save
            </button>
            <button
              type="button"
              onClick={() => setShowCreate(false)}
              className="rounded-md border border-slate-200 px-3 py-2 text-sm text-slate-700"
            >
              Cancel
            </button>
          </div>
        </div>
      )}

      <div className="overflow-hidden rounded-xl border border-slate-200/80 bg-white" data-testid="college-courses-table">
        <table className="w-full text-left text-sm">
          <thead className="border-b border-slate-100 bg-slate-50/80 text-xs uppercase tracking-wide text-slate-500">
            <tr>
              <th className="px-4 py-3">Code</th>
              <th className="px-4 py-3">Name</th>
              <th className="px-4 py-3">Department</th>
              <th className="px-4 py-3">Credits</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">Updated</th>
            </tr>
          </thead>
          <tbody>
            {filtered.length === 0 ? (
              <tr>
                <td colSpan={6} className="px-4 py-12 text-center text-slate-500" data-testid="college-courses-empty">
                  No courses yet
                </td>
              </tr>
            ) : (
              filtered.map((c) => (
                <tr key={c.id} className="border-b border-slate-50 last:border-0">
                  <td className="px-4 py-3 font-medium text-slate-900">{c.code}</td>
                  <td className="px-4 py-3 text-slate-700">{c.name}</td>
                  <td className="px-4 py-3 text-slate-600">{c.department}</td>
                  <td className="px-4 py-3 text-slate-600">{c.credits}</td>
                  <td className="px-4 py-3">
                    <span className="rounded-full bg-slate-100 px-2 py-0.5 text-xs text-slate-700">{c.status}</span>
                  </td>
                  <td className="px-4 py-3 text-slate-500">{c.updatedAt || '—'}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
