'use client';

import { Suspense, useEffect, useState } from 'react';
import { useSearchParams } from 'next/navigation';
import { DirectoryShell } from '../directory-shell';

type ReferralRow = {
  id: string;
  subjectType?: string;
  sourceRecordRef?: string;
  sourceOwner?: string;
  fieldCategory?: string;
  reason?: string;
  status?: string;
  createdAt?: string;
};

function CorrectionsContent() {
  const searchParams = useSearchParams();
  const [items, setItems] = useState<ReferralRow[]>([]);
  const [sourceRecordRef, setSourceRecordRef] = useState(searchParams?.get('ref') || '');
  const [sourceOwner, setSourceOwner] = useState('STUDENT_MODULE');
  const [fieldCategory, setFieldCategory] = useState('INSTITUTIONAL_CONTACT');
  const [reason, setReason] = useState('');
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = async () => {
    const res = await fetch('/api/college/directory?view=corrections', { cache: 'no-store' });
    const body = (await res.json().catch(() => ({}))) as { items?: ReferralRow[]; message?: string };
    if (!res.ok) setError(body.message || 'Unable to load correction referrals.');
    else setItems(body.items || []);
  };

  useEffect(() => {
    void load();
  }, []);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setNotice(null);
    const res = await fetch('/api/college/directory', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        action: 'create-correction',
        subjectType: sourceOwner === 'HRM_01' ? 'FACULTY' : 'STUDENT',
        sourceRecordRef,
        sourceOwner,
        fieldCategory,
        reason,
      }),
    });
    const body = (await res.json().catch(() => ({}))) as { status?: string; note?: string; message?: string };
    if (!res.ok) setError(body.message || 'Could not record referral.');
    else {
      setNotice(`${body.status}: ${body.note || 'Guided referral recorded.'}`);
      setSourceRecordRef('');
      setReason('');
      void load();
    }
  };

  return (
    <DirectoryShell
      title="Correction Referrals"
      subtitle="Interim guided referral (CO-03). Referrals are recorded locally and never claimed as submitted to Student Module or HRM-01."
    >
      <div className="space-y-5">
        <div className="bg-[#FEF3C7] border border-[#FDE68A] text-[#92400E] rounded p-3 text-xs">
          Source-side correction intake is HELD (CO-03). CADM-04 records referrals locally as guided handoffs and never directly updates Student Module or HRM-01 records.
        </div>
        {error && <div className="bg-[#FEF2F2] border border-[#FECACA] text-[#991B1B] rounded p-3 text-sm">{error}</div>}
        {notice && <div className="bg-[#DCFCE7] border border-[#86EFAC] text-[#166534] rounded p-3 text-sm">{notice}</div>}

        <form onSubmit={handleSubmit} className="bg-white border border-[#CBD5E1] rounded p-4 grid grid-cols-1 md:grid-cols-4 gap-3">
          <input
            required
            placeholder="Source Record Ref"
            value={sourceRecordRef}
            onChange={(e) => setSourceRecordRef(e.target.value)}
            className="px-3 py-2 text-sm border border-[#CBD5E1] rounded"
          />
          <select
            value={sourceOwner}
            onChange={(e) => setSourceOwner(e.target.value)}
            className="px-3 py-2 text-sm border border-[#CBD5E1] rounded bg-white"
          >
            <option value="STUDENT_MODULE">Student Module</option>
            <option value="HRM_01">HRM-01</option>
          </select>
          <input
            required
            placeholder="Field Category"
            value={fieldCategory}
            onChange={(e) => setFieldCategory(e.target.value)}
            className="px-3 py-2 text-sm border border-[#CBD5E1] rounded"
          />
          <div className="flex gap-2">
            <input
              required
              placeholder="Correction Reason"
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              className="flex-1 px-3 py-2 text-sm border border-[#CBD5E1] rounded"
            />
            <button type="submit" className="px-4 py-2 bg-[#1F6FEB] text-white text-sm font-medium rounded">
              Record
            </button>
          </div>
        </form>

        <div className="bg-white border border-[#CBD5E1] rounded overflow-hidden">
          <table className="w-full text-left border-collapse text-sm">
            <thead>
              <tr className="bg-[#F8FAFC] border-b border-[#E2E8F0] text-xs font-semibold text-[#475569] uppercase">
                <th className="py-3 px-4">Source Ref</th>
                <th className="py-3 px-4">Owner</th>
                <th className="py-3 px-4">Field Category</th>
                <th className="py-3 px-4">Reason</th>
                <th className="py-3 px-4">Status</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#E2E8F0]">
              {items.length === 0 ? (
                <tr>
                  <td colSpan={5} className="py-8 text-center text-[#64748B]">No correction referrals recorded.</td>
                </tr>
              ) : (
                items.map((r) => (
                  <tr key={r.id}>
                    <td className="py-3 px-4 font-mono text-xs">{r.sourceRecordRef}</td>
                    <td className="py-3 px-4 text-xs">{r.sourceOwner}</td>
                    <td className="py-3 px-4 text-xs">{r.fieldCategory}</td>
                    <td className="py-3 px-4 text-xs text-[#475569]">{r.reason}</td>
                    <td className="py-3 px-4 text-xs font-semibold">{r.status}</td>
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

export default function CorrectionsPage() {
  return (
    <Suspense fallback={<div className="p-8 text-sm text-[#475569]">Loading correction referrals...</div>}>
      <CorrectionsContent />
    </Suspense>
  );
}
