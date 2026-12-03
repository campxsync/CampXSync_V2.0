'use client';

import { Suspense, useEffect, useState } from 'react';
import { useSearchParams } from 'next/navigation';
import { DirectoryShell } from '../directory-shell';

type HistoryRow = {
  id: string;
  entityKind?: string;
  subjectRefId?: string;
  fromStatus?: string | null;
  toStatus?: string;
  note?: string;
  auditEventId?: string;
  createdAt?: string;
};

function PersonHistoryContent() {
  const searchParams = useSearchParams();
  const [subjectRefId, setSubjectRefId] = useState(searchParams?.get('subjectRefId') || '');
  const [items, setItems] = useState<HistoryRow[]>([]);
  const [error, setError] = useState<string | null>(null);

  const load = async (ref: string) => {
    const res = await fetch(`/api/college/directory?view=history&subjectRefId=${encodeURIComponent(ref)}`, {
      cache: 'no-store',
    });
    const body = (await res.json().catch(() => ({}))) as { items?: HistoryRow[]; message?: string };
    if (!res.ok) setError(body.message || 'Unable to load history.');
    else setItems(body.items || []);
  };

  useEffect(() => {
    void load(subjectRefId);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <DirectoryShell
      title="Person History"
      subtitle="College-scoped history of findings, correction referrals, and account-link transitions (linked to shared audit.events)."
    >
      <div className="space-y-4">
        <form
          onSubmit={(e) => {
            e.preventDefault();
            void load(subjectRefId);
          }}
          className="bg-white border border-[#CBD5E1] rounded p-4 flex gap-3"
        >
          <input
            placeholder="Filter by Subject Ref ID (optional)"
            value={subjectRefId}
            onChange={(e) => setSubjectRefId(e.target.value)}
            className="flex-1 px-3 py-2 text-sm border border-[#CBD5E1] rounded"
          />
          <button type="submit" className="px-4 py-2 bg-[#1F6FEB] text-white text-sm font-medium rounded">
            Load History
          </button>
        </form>

        {error && <div className="bg-[#FEF2F2] border border-[#FECACA] text-[#991B1B] rounded p-3 text-sm">{error}</div>}

        <div className="bg-white border border-[#CBD5E1] rounded overflow-hidden">
          <table className="w-full text-left border-collapse text-sm">
            <thead>
              <tr className="bg-[#F8FAFC] border-b border-[#E2E8F0] text-xs font-semibold text-[#475569] uppercase">
                <th className="py-3 px-4">Kind</th>
                <th className="py-3 px-4">Subject Ref</th>
                <th className="py-3 px-4">Transition</th>
                <th className="py-3 px-4">Note</th>
                <th className="py-3 px-4">Shared Audit ID</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#E2E8F0]">
              {items.length === 0 ? (
                <tr>
                  <td colSpan={5} className="py-8 text-center text-[#64748B]">No history entries found.</td>
                </tr>
              ) : (
                items.map((h) => (
                  <tr key={h.id}>
                    <td className="py-3 px-4 text-xs font-medium">{h.entityKind}</td>
                    <td className="py-3 px-4 font-mono text-xs">{h.subjectRefId}</td>
                    <td className="py-3 px-4 text-xs">{h.fromStatus ? `${h.fromStatus} → ` : ''}{h.toStatus}</td>
                    <td className="py-3 px-4 text-xs text-[#475569]">{h.note || '—'}</td>
                    <td className="py-3 px-4 font-mono text-xs text-[#64748B]">{h.auditEventId || '—'}</td>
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

export default function PersonHistoryPage() {
  return (
    <Suspense fallback={<div className="p-8 text-sm text-[#475569]">Loading history...</div>}>
      <PersonHistoryContent />
    </Suspense>
  );
}
