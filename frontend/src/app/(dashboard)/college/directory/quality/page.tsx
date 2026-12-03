'use client';

import { Suspense, useEffect, useState } from 'react';
import { useSearchParams } from 'next/navigation';
import { ShieldAlert, CheckCircle2 } from 'lucide-react';
import { DirectoryShell } from '../directory-shell';

type FindingRow = {
  id: string;
  subjectType?: string;
  subjectRefId?: string;
  subjectDisplayLabel?: string;
  findingType?: string;
  confidence?: string;
  status?: string;
  routedTo?: string;
  routingMode?: string;
  summary?: string;
  dismissReason?: string;
  createdAt?: string;
};

const FINDING_TYPES = [
  'PERSON_WITHOUT_ACCOUNT',
  'ACCOUNT_WITHOUT_PERSON',
  'PERSON_ACCOUNT_MISMATCH',
  'UNCERTAIN_MATCH',
  'POSSIBLE_DUPLICATE_STUDENT',
  'POSSIBLE_DUPLICATE_FACULTY',
  'MISSING_REQUIRED_FIELD',
  'CONFLICTING_SOURCE_VALUES',
  'STALE_OR_UNAVAILABLE_SOURCE',
  'UNRESOLVED_DEPARTMENT_CAMPUS_REF',
  'REJECTED_CORRECTION',
];

function QualityQueueContent() {
  const searchParams = useSearchParams();
  const [items, setItems] = useState<FindingRow[]>([]);
  const [statusFilter, setStatusFilter] = useState('');
  const [subjectRefId, setSubjectRefId] = useState(searchParams?.get('ref') || '');
  const [subjectDisplayLabel, setSubjectDisplayLabel] = useState('');
  const [findingType, setFindingType] = useState('PERSON_WITHOUT_ACCOUNT');
  const [summary, setSummary] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const load = async (filter: string) => {
    const qs = new URLSearchParams({ view: 'findings' });
    if (filter) qs.set('status', filter);
    const res = await fetch(`/api/college/directory?${qs.toString()}`, { cache: 'no-store' });
    const body = (await res.json().catch(() => ({}))) as { items?: FindingRow[]; message?: string };
    if (!res.ok) setError(body.message || 'Unable to load quality queue.');
    else setItems(body.items || []);
  };

  useEffect(() => {
    void load(statusFilter);
  }, [statusFilter]);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setNotice(null);
    const res = await fetch('/api/college/directory', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        action: 'create-finding',
        subjectType: 'STUDENT',
        subjectRefId,
        subjectDisplayLabel,
        findingType,
        confidence: 'REVIEW_ONLY',
        summary,
      }),
    });
    const body = (await res.json().catch(() => ({}))) as { id?: string; message?: string };
    if (!res.ok) setError(body.message || 'Could not raise finding.');
    else {
      setNotice(`Finding raised (${body.id}). No automatic merge performed.`);
      setSubjectRefId('');
      setSubjectDisplayLabel('');
      setSummary('');
      void load(statusFilter);
    }
  };

  const handleTransition = async (id: string, nextStatus: string) => {
    setError(null);
    setNotice(null);
    const dismissReason = nextStatus === 'DISMISSED' ? 'Reviewed and dismissed by College Admin' : undefined;
    const routedTo = nextStatus === 'ROUTED' ? 'Student Module / CADM-02' : undefined;
    const res = await fetch('/api/college/directory', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action: 'transition-finding', id, status: nextStatus, routedTo, dismissReason }),
    });
    const body = (await res.json().catch(() => ({}))) as { status?: string; message?: string };
    if (!res.ok) setError(body.message || 'Status transition failed.');
    else {
      setNotice(`Finding transitioned to ${body.status}.`);
      void load(statusFilter);
    }
  };

  return (
    <DirectoryShell
      title="Data Quality Queue"
      subtitle="OPEN → UNDER_REVIEW → ROUTED → RESOLVED / DISMISSED · Duplicates are review findings only (never auto-merged)."
    >
      <div className="space-y-5">
        <div className="bg-[#EFF6FF] border border-[#BFDBFE] text-[#1E3A8A] rounded p-3 text-xs">
          No automatic merge ever. Duplicate and missing-link findings are review findings only.
        </div>

        {error && (
          <div className="bg-[#FEF2F2] border border-[#FECACA] text-[#991B1B] rounded p-3 text-sm flex items-center gap-2">
            <ShieldAlert className="w-4 h-4 shrink-0" />
            <span>{error}</span>
          </div>
        )}
        {notice && (
          <div className="bg-[#DCFCE7] border border-[#86EFAC] text-[#166534] rounded p-3 text-sm flex items-center gap-2">
            <CheckCircle2 className="w-4 h-4 shrink-0" />
            <span>{notice}</span>
          </div>
        )}

        <form onSubmit={handleCreate} className="bg-white border border-[#CBD5E1] rounded p-4 grid grid-cols-1 md:grid-cols-4 gap-3">
          <input
            data-testid="cadm04-finding-ref"
            required
            placeholder="Subject Ref ID"
            value={subjectRefId}
            onChange={(e) => setSubjectRefId(e.target.value)}
            className="px-3 py-2 text-sm border border-[#CBD5E1] rounded"
          />
          <input
            placeholder="Display Label (T1)"
            value={subjectDisplayLabel}
            onChange={(e) => setSubjectDisplayLabel(e.target.value)}
            className="px-3 py-2 text-sm border border-[#CBD5E1] rounded"
          />
          <select
            value={findingType}
            onChange={(e) => setFindingType(e.target.value)}
            className="px-3 py-2 text-sm border border-[#CBD5E1] rounded bg-white"
          >
            {FINDING_TYPES.map((t) => (
              <option key={t} value={t}>{t}</option>
            ))}
          </select>
          <div className="flex gap-2">
            <input
              placeholder="Summary"
              value={summary}
              onChange={(e) => setSummary(e.target.value)}
              className="flex-1 px-3 py-2 text-sm border border-[#CBD5E1] rounded"
            />
            <button type="submit" className="px-4 py-2 bg-[#1F6FEB] text-white text-sm font-medium rounded">
              Raise
            </button>
          </div>
        </form>

        <div className="flex flex-wrap gap-2">
          {['', 'OPEN', 'UNDER_REVIEW', 'ROUTED', 'RESOLVED', 'DISMISSED'].map((st) => (
            <button
              key={st || 'ALL'}
              type="button"
              onClick={() => setStatusFilter(st)}
              className={`px-3 py-1 rounded-full text-xs font-medium border ${
                statusFilter === st
                  ? 'bg-[#1F6FEB] text-white border-[#1F6FEB]'
                  : 'bg-white text-[#475569] border-[#CBD5E1]'
              }`}
            >
              {st || 'ALL'}
            </button>
          ))}
        </div>

        <div className="bg-white border border-[#CBD5E1] rounded overflow-hidden">
          <table className="w-full text-left border-collapse text-sm" data-testid="cadm04-quality-table">
            <thead>
              <tr className="bg-[#F8FAFC] border-b border-[#E2E8F0] text-xs font-semibold text-[#475569] uppercase">
                <th className="py-3 px-4">Type</th>
                <th className="py-3 px-4">Subject</th>
                <th className="py-3 px-4">Status</th>
                <th className="py-3 px-4">Routing</th>
                <th className="py-3 px-4 text-right">Transitions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#E2E8F0]">
              {items.length === 0 ? (
                <tr>
                  <td colSpan={5} className="py-8 text-center text-[#64748B]">No findings in this queue.</td>
                </tr>
              ) : (
                items.map((row) => (
                  <tr key={row.id}>
                    <td className="py-3 px-4 text-xs font-medium">{row.findingType}</td>
                    <td className="py-3 px-4">
                      <div className="font-medium text-[#0F172A]">{row.subjectDisplayLabel || row.subjectRefId}</div>
                      <div className="text-xs text-[#64748B]">{row.summary}</div>
                    </td>
                    <td className="py-3 px-4 text-xs font-semibold">{row.status}</td>
                    <td className="py-3 px-4 text-xs text-[#475569]">{row.routingMode || '—'}</td>
                    <td className="py-3 px-4 text-right space-x-2">
                      {row.status === 'OPEN' && (
                        <button onClick={() => void handleTransition(row.id, 'UNDER_REVIEW')} className="text-xs text-[#1F6FEB] hover:underline">
                          Review
                        </button>
                      )}
                      {row.status === 'UNDER_REVIEW' && (
                        <>
                          <button onClick={() => void handleTransition(row.id, 'ROUTED')} className="text-xs text-[#1F6FEB] hover:underline">
                            Route
                          </button>
                          <button onClick={() => void handleTransition(row.id, 'DISMISSED')} className="text-xs text-[#991B1B] hover:underline">
                            Dismiss
                          </button>
                        </>
                      )}
                      {row.status === 'ROUTED' && (
                        <button onClick={() => void handleTransition(row.id, 'RESOLVED')} className="text-xs text-[#166534] hover:underline">
                          Resolve
                        </button>
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </DirectoryShell>
  );
}

export default function QualityQueuePage() {
  return (
    <Suspense fallback={<div className="p-8 text-sm text-[#475569]">Loading quality queue...</div>}>
      <QualityQueueContent />
    </Suspense>
  );
}
