'use client';

import { Suspense, useEffect, useState } from 'react';
import { useSearchParams } from 'next/navigation';
import { DirectoryShell } from '../directory-shell';

type LinkRow = {
  id: string;
  subjectType?: string;
  personRecordRef?: string;
  targetAccountRef?: string;
  reason?: string;
  status?: string;
  requestedByUserId?: string;
  reviewedByUserId?: string;
};

function AccountLinksContent() {
  const searchParams = useSearchParams();
  const [items, setItems] = useState<LinkRow[]>([]);
  const [personRecordRef, setPersonRecordRef] = useState(searchParams?.get('ref') || '');
  const [targetAccountRef, setTargetAccountRef] = useState('');
  const [reason, setReason] = useState('');
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = async () => {
    const res = await fetch('/api/college/directory?view=account-links', { cache: 'no-store' });
    const body = (await res.json().catch(() => ({}))) as { items?: LinkRow[]; message?: string };
    if (!res.ok) setError(body.message || 'Unable to load account link requests.');
    else setItems(body.items || []);
  };

  useEffect(() => {
    void load();
  }, []);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setNotice(null);
    const res = await fetch('/api/college/directory', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        action: 'create-link-request',
        subjectType: 'STUDENT',
        personRecordRef,
        targetAccountRef,
        reason,
      }),
    });
    const body = (await res.json().catch(() => ({}))) as { id?: string; message?: string };
    if (!res.ok) setError(body.message || 'Could not raise account link request.');
    else {
      setNotice(`Account link request raised (${body.id}). Awaiting independent reviewer.`);
      setPersonRecordRef('');
      setTargetAccountRef('');
      setReason('');
      void load();
    }
  };

  const handleReview = async (id: string, decisionStatus: 'APPROVED_FOR_LINK' | 'REJECTED') => {
    setError(null);
    setNotice(null);
    const res = await fetch('/api/college/directory', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        action: 'review-link-request',
        id,
        decisionStatus,
        reviewNote: `Reviewed as ${decisionStatus}`,
      }),
    });
    const body = (await res.json().catch(() => ({}))) as { status?: string; message?: string };
    if (!res.ok) setError(body.message || 'Review failed.');
    else {
      setNotice(`Link request updated: ${body.status}.`);
      void load();
    }
  };

  return (
    <DirectoryShell
      title="Account Link Requests"
      subtitle="CADM-04 raises link requests and stores references only. CADM-02 / shared IAM performs linking; requester cannot self-approve (SoD)."
    >
      <div className="space-y-5">
        <div className="bg-[#EFF6FF] border border-[#BFDBFE] text-[#1E3A8A] rounded p-3 text-xs">
          Separation of Duties enforced: the operator who raises a link request cannot approve or execute it.
        </div>
        {error && <div className="bg-[#FEF2F2] border border-[#FECACA] text-[#991B1B] rounded p-3 text-sm">{error}</div>}
        {notice && <div className="bg-[#DCFCE7] border border-[#86EFAC] text-[#166534] rounded p-3 text-sm">{notice}</div>}

        <form onSubmit={handleCreate} className="bg-white border border-[#CBD5E1] rounded p-4 grid grid-cols-1 md:grid-cols-4 gap-3">
          <input
            required
            placeholder="Person Record Ref"
            value={personRecordRef}
            onChange={(e) => setPersonRecordRef(e.target.value)}
            className="px-3 py-2 text-sm border border-[#CBD5E1] rounded"
          />
          <input
            placeholder="Target Account Ref (optional)"
            value={targetAccountRef}
            onChange={(e) => setTargetAccountRef(e.target.value)}
            className="px-3 py-2 text-sm border border-[#CBD5E1] rounded"
          />
          <input
            required
            placeholder="Reason"
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            className="px-3 py-2 text-sm border border-[#CBD5E1] rounded"
          />
          <button type="submit" className="px-4 py-2 bg-[#1F6FEB] text-white text-sm font-medium rounded">
            Raise Link Request
          </button>
        </form>

        <div className="bg-white border border-[#CBD5E1] rounded overflow-hidden">
          <table className="w-full text-left border-collapse text-sm">
            <thead>
              <tr className="bg-[#F8FAFC] border-b border-[#E2E8F0] text-xs font-semibold text-[#475569] uppercase">
                <th className="py-3 px-4">Person Ref</th>
                <th className="py-3 px-4">Target Account</th>
                <th className="py-3 px-4">Reason</th>
                <th className="py-3 px-4">Status</th>
                <th className="py-3 px-4 text-right">Review (SoD)</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#E2E8F0]">
              {items.length === 0 ? (
                <tr>
                  <td colSpan={5} className="py-8 text-center text-[#64748B]">No account link requests.</td>
                </tr>
              ) : (
                items.map((r) => (
                  <tr key={r.id}>
                    <td className="py-3 px-4 font-mono text-xs">{r.personRecordRef}</td>
                    <td className="py-3 px-4 font-mono text-xs">{r.targetAccountRef || '—'}</td>
                    <td className="py-3 px-4 text-xs text-[#475569]">{r.reason}</td>
                    <td className="py-3 px-4 text-xs font-semibold">{r.status}</td>
                    <td className="py-3 px-4 text-right space-x-2">
                      {r.status === 'PENDING_REVIEW' && (
                        <>
                          <button onClick={() => void handleReview(r.id, 'APPROVED_FOR_LINK')} className="text-xs text-[#1F6FEB] hover:underline">
                            Approve
                          </button>
                          <button onClick={() => void handleReview(r.id, 'REJECTED')} className="text-xs text-[#991B1B] hover:underline">
                            Reject
                          </button>
                        </>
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

export default function AccountLinksPage() {
  return (
    <Suspense fallback={<div className="p-8 text-sm text-[#475569]">Loading account links...</div>}>
      <AccountLinksContent />
    </Suspense>
  );
}
