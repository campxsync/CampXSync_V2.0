'use client';

import { useState, useTransition } from 'react';
import { AlertCircle, Plus, Search } from 'lucide-react';

export type AssessmentRow = {
  id: string;
  code: string;
  name: string;
  subjectId: string;
  totalMarks: number | string;
  status: string;
  updatedAt?: string;
};

export function AssessmentsManager({
  initialAssessments,
  serviceUnavailable,
  serviceErrorMessage,
}: {
  initialAssessments: AssessmentRow[];
  serviceUnavailable?: boolean;
  serviceErrorMessage?: string;
}) {
  const [rows, setRows] = useState(initialAssessments);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [denied, setDenied] = useState(false);
  const [showCreate, setShowCreate] = useState(false);
  const [code, setCode] = useState('');
  const [name, setName] = useState('');
  const [subjectId, setSubjectId] = useState('a0000000-0000-0000-0000-000000000038');
  const [totalMarks, setTotalMarks] = useState('100');
  const [pending, startTransition] = useTransition();

  const filtered = rows.filter((a) => {
    const q = query.trim().toLowerCase();
    const matchesQ =
      !q ||
      a.code.toLowerCase().includes(q) ||
      a.name.toLowerCase().includes(q) ||
      a.subjectId.toLowerCase().includes(q);
    const matchesStatus = !statusFilter || a.status.toUpperCase() === statusFilter;
    return matchesQ && matchesStatus;
  });

  function refresh() {
    startTransition(async () => {
      setError(null);
      setDenied(false);
      const res = await fetch('/api/college/assessments', { cache: 'no-store' });
      if (res.status === 403) {
        setDenied(true);
        return;
      }
      if (!res.ok) {
        setError('Unable to refresh assessments from the academic service.');
        return;
      }
      const data = await res.json();
      const raw = Array.isArray(data.data) ? data.data : Array.isArray(data) ? data : [];
      setRows(
        raw.map((a: Record<string, unknown>) => ({
          id: String(a.id || ''),
          code: String(a.assessmentCode || a.code || ''),
          name: String(a.assessmentName || a.name || ''),
          subjectId: String(a.subjectId || '—'),
          totalMarks: (a.totalMarks as number) ?? '—',
          status: String(a.status || 'DRAFT'),
          updatedAt: a.updatedAt ? String(a.updatedAt) : undefined,
        }))
      );
    });
  }

  function createAssessment() {
    startTransition(async () => {
      setError(null);
      setDenied(false);
      const res = await fetch('/api/college/assessments', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          assessmentCode: code.trim(),
          assessmentName: name.trim(),
          subjectId: subjectId.trim() || undefined,
          totalMarks: Number(totalMarks) || 100,
        }),
      });
      if (res.status === 403) {
        setDenied(true);
        return;
      }
      if (!res.ok) {
        const body = await res.json().catch(() => ({}));
        setError(body.detail || body.title || body.message || 'Create assessment failed.');
        return;
      }
      setShowCreate(false);
      setCode('');
      setName('');
      refresh();
    });
  }

  return (
    <div className="space-y-4" data-testid="college-assessments-manager">
      {serviceUnavailable && (
        <div className="flex items-center gap-3 rounded-md border border-amber-300 bg-amber-50 p-4 text-xs text-amber-900">
          <AlertCircle className="h-5 w-5 shrink-0 text-amber-600" />
          <span>{serviceErrorMessage || 'Assessment Mapping service unavailable.'}</span>
        </div>
      )}
      {denied && (
        <div
          className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800"
          data-testid="college-assessments-denied"
        >
          You do not have permission to modify assessment structures.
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
            data-testid="college-assessments-search"
            className="w-full rounded-md border border-slate-200 bg-white py-2 pl-9 pr-3 text-sm outline-none focus:border-blue-600"
            placeholder="Search code, name, subject"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
          />
        </div>
        {(['DRAFT', 'ACTIVE', 'PUBLISHED', 'RETIRED'] as const).map((s) => (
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
          data-testid="college-assessments-create"
          onClick={() => setShowCreate(true)}
          className="inline-flex items-center gap-2 rounded-md bg-[#0057c3] px-3 py-2 text-sm font-medium text-white hover:bg-[#004199]"
        >
          <Plus className="h-4 w-4" />
          Create structure
        </button>
      </div>

      {showCreate && (
        <div className="space-y-3 rounded-xl border border-slate-200 bg-white p-4">
          <h3 className="text-sm font-semibold text-slate-900">New assessment structure</h3>
          <div className="grid gap-3 sm:grid-cols-2">
            <input
              className="rounded-md border border-slate-200 px-3 py-2 text-sm"
              placeholder="Code"
              value={code}
              onChange={(e) => setCode(e.target.value)}
              data-testid="college-assessments-create-code"
            />
            <input
              className="rounded-md border border-slate-200 px-3 py-2 text-sm"
              placeholder="Name"
              value={name}
              onChange={(e) => setName(e.target.value)}
              data-testid="college-assessments-create-name"
            />
            <input
              className="rounded-md border border-slate-200 px-3 py-2 text-sm"
              placeholder="Subject ID (UUID)"
              value={subjectId}
              onChange={(e) => setSubjectId(e.target.value)}
              data-testid="college-assessments-create-subject"
            />
            <input
              className="rounded-md border border-slate-200 px-3 py-2 text-sm"
              placeholder="Total marks"
              value={totalMarks}
              onChange={(e) => setTotalMarks(e.target.value)}
              data-testid="college-assessments-create-marks"
            />
          </div>
          <div className="flex gap-2">
            <button
              type="button"
              disabled={pending || !code.trim() || !name.trim()}
              onClick={createAssessment}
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

      <div className="overflow-hidden rounded-xl border border-slate-200/80 bg-white" data-testid="college-assessments-table">
        <table className="w-full text-left text-sm">
          <thead className="border-b border-slate-100 bg-slate-50/80 text-xs uppercase tracking-wide text-slate-500">
            <tr>
              <th className="px-4 py-3">Code</th>
              <th className="px-4 py-3">Name</th>
              <th className="px-4 py-3">Subject</th>
              <th className="px-4 py-3">Marks</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">Updated</th>
            </tr>
          </thead>
          <tbody>
            {filtered.length === 0 ? (
              <tr>
                <td colSpan={6} className="px-4 py-12 text-center text-slate-500" data-testid="college-assessments-empty">
                  No assessment structures yet
                </td>
              </tr>
            ) : (
              filtered.map((a) => (
                <tr key={a.id} className="border-b border-slate-50 last:border-0">
                  <td className="px-4 py-3 font-medium text-slate-900">{a.code}</td>
                  <td className="px-4 py-3 text-slate-700">{a.name}</td>
                  <td className="px-4 py-3 font-mono text-xs text-slate-600">{a.subjectId}</td>
                  <td className="px-4 py-3 text-slate-600">{a.totalMarks}</td>
                  <td className="px-4 py-3">
                    <span className="rounded-full bg-slate-100 px-2 py-0.5 text-xs text-slate-700">{a.status}</span>
                  </td>
                  <td className="px-4 py-3 text-slate-500">{a.updatedAt || '—'}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
