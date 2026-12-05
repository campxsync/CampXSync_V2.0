'use client';

import { useState, useTransition } from 'react';
import { AlertCircle, Plus, Search } from 'lucide-react';

export type ResourceRow = {
  id: string;
  title: string;
  resourceType: string;
  status: string;
  externalUrl: string;
  updatedAt?: string;
};

export function ResourcesManager({
  initialResources,
  serviceUnavailable,
  serviceErrorMessage,
}: {
  initialResources: ResourceRow[];
  serviceUnavailable?: boolean;
  serviceErrorMessage?: string;
}) {
  const [rows, setRows] = useState(initialResources);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [denied, setDenied] = useState(false);
  const [showCreate, setShowCreate] = useState(false);
  const [title, setTitle] = useState('');
  const [resourceType, setResourceType] = useState('REFERENCE_LINK');
  const [externalUrl, setExternalUrl] = useState('https://example.edu/resource');
  const [pending, startTransition] = useTransition();

  const filtered = rows.filter((r) => {
    const q = query.trim().toLowerCase();
    const matchesQ =
      !q ||
      r.title.toLowerCase().includes(q) ||
      r.resourceType.toLowerCase().includes(q) ||
      r.externalUrl.toLowerCase().includes(q);
    const matchesStatus = !statusFilter || r.status.toUpperCase() === statusFilter;
    return matchesQ && matchesStatus;
  });

  function mapRows(raw: Record<string, unknown>[]): ResourceRow[] {
    return raw.map((r) => ({
      id: String(r.id || ''),
      title: String(r.title || r.name || ''),
      resourceType: String(r.resourceType || r.type || 'REFERENCE_LINK'),
      status: String(r.status || 'DRAFT'),
      externalUrl: String(r.externalUrl || r.url || '—'),
      updatedAt: r.updatedAt ? String(r.updatedAt) : undefined,
    }));
  }

  function refresh() {
    startTransition(async () => {
      setError(null);
      setDenied(false);
      const res = await fetch('/api/college/learning-resources', { cache: 'no-store' });
      if (res.status === 403) {
        setDenied(true);
        return;
      }
      if (!res.ok) {
        setError('Unable to refresh learning resources from the LMS resource service.');
        return;
      }
      const data = await res.json();
      const raw = Array.isArray(data.data) ? data.data : Array.isArray(data) ? data : [];
      setRows(mapRows(raw));
    });
  }

  function createResource() {
    startTransition(async () => {
      setError(null);
      setDenied(false);
      const res = await fetch('/api/college/learning-resources', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          title: title.trim(),
          resourceType: resourceType.trim() || 'REFERENCE_LINK',
          externalUrl: externalUrl.trim(),
        }),
      });
      if (res.status === 403) {
        setDenied(true);
        return;
      }
      if (!res.ok) {
        const body = await res.json().catch(() => ({}));
        setError(body.detail || body.title || body.message || 'Create learning resource failed.');
        return;
      }
      setShowCreate(false);
      setTitle('');
      refresh();
    });
  }

  return (
    <div className="space-y-4" data-testid="college-learning-resources-manager">
      {serviceUnavailable && (
        <div className="flex items-center gap-3 rounded-md border border-amber-300 bg-amber-50 p-4 text-xs text-amber-900">
          <AlertCircle className="h-5 w-5 shrink-0 text-amber-600" />
          <span>{serviceErrorMessage || 'Learning Resources service unavailable.'}</span>
        </div>
      )}
      {denied && (
        <div
          className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800"
          data-testid="college-learning-resources-denied"
        >
          You do not have permission to modify learning resources (lms07).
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
            data-testid="college-learning-resources-search"
            className="w-full rounded-md border border-slate-200 bg-white py-2 pl-9 pr-3 text-sm outline-none focus:border-blue-600"
            placeholder="Search title, type, URL"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
          />
        </div>
        {(['DRAFT', 'PUBLISHED', 'ARCHIVED'] as const).map((s) => (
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
          data-testid="college-learning-resources-create"
          onClick={() => setShowCreate(true)}
          className="inline-flex items-center gap-2 rounded-md bg-[#0057c3] px-3 py-2 text-sm font-medium text-white hover:bg-[#004199]"
        >
          <Plus className="h-4 w-4" />
          Create resource
        </button>
      </div>

      {showCreate && (
        <div className="space-y-3 rounded-xl border border-slate-200 bg-white p-4">
          <h3 className="text-sm font-semibold text-slate-900">New learning resource</h3>
          <div className="grid gap-3 sm:grid-cols-2">
            <input
              className="rounded-md border border-slate-200 px-3 py-2 text-sm"
              placeholder="Title"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              data-testid="college-learning-resources-create-title"
            />
            <input
              className="rounded-md border border-slate-200 px-3 py-2 text-sm"
              placeholder="Type (REFERENCE_LINK, VIDEO, SYLLABUS…)"
              value={resourceType}
              onChange={(e) => setResourceType(e.target.value)}
              data-testid="college-learning-resources-create-type"
            />
            <input
              className="rounded-md border border-slate-200 px-3 py-2 text-sm sm:col-span-2"
              placeholder="External URL"
              value={externalUrl}
              onChange={(e) => setExternalUrl(e.target.value)}
              data-testid="college-learning-resources-create-url"
            />
          </div>
          <div className="flex gap-2">
            <button
              type="button"
              disabled={pending || !title.trim() || !externalUrl.trim()}
              onClick={createResource}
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

      <div
        className="overflow-hidden rounded-xl border border-slate-200/80 bg-white"
        data-testid="college-learning-resources-table"
      >
        <table className="w-full text-left text-sm">
          <thead className="border-b border-slate-100 bg-slate-50/80 text-xs uppercase tracking-wide text-slate-500">
            <tr>
              <th className="px-4 py-3">Title</th>
              <th className="px-4 py-3">Type</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3">External URL</th>
              <th className="px-4 py-3">Updated</th>
            </tr>
          </thead>
          <tbody>
            {filtered.length === 0 ? (
              <tr>
                <td
                  colSpan={5}
                  className="px-4 py-12 text-center text-slate-500"
                  data-testid="college-learning-resources-empty"
                >
                  No learning resources yet
                </td>
              </tr>
            ) : (
              filtered.map((r) => (
                <tr key={r.id} className="border-b border-slate-50 last:border-0">
                  <td className="px-4 py-3 font-medium text-slate-900">{r.title}</td>
                  <td className="px-4 py-3 text-slate-600">{r.resourceType}</td>
                  <td className="px-4 py-3">
                    <span className="rounded-full bg-slate-100 px-2 py-0.5 text-xs text-slate-700">
                      {r.status}
                    </span>
                  </td>
                  <td className="px-4 py-3 font-mono text-xs text-slate-600">{r.externalUrl}</td>
                  <td className="px-4 py-3 text-slate-500">{r.updatedAt || '—'}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
