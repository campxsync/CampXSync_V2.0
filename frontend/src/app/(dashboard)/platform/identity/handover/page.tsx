'use client';

import { useEffect, useState } from 'react';
import { cn } from '@/lib/utils';
import { IadmPageLayout, iadmDeskSectionClass } from '../iadm-desk-chrome';

type Handover = {
  id: string;
  tenantId: string;
  tenantCode?: string;
  tenantName?: string;
  firstAdminUserRef?: string | null;
  appointedByRef?: string | null;
  handedOverAt?: string | null;
  status: string;
  cadm02AcceptedAt?: string | null;
  cadm02Interim?: boolean;
};

export default function HandoverStatusPage() {
  const [handovers, setHandovers] = useState<Handover[]>([]);
  const [source, setSource] = useState('');
  const [err, setErr] = useState<string | null>(null);

  useEffect(() => {
    (async () => {
      const res = await fetch('/api/platform/identity/handover');
      const data = await res.json();
      if (!res.ok) { setErr(data.detail || data.errorCode); return; }
      setHandovers(Array.isArray(data.handovers) ? data.handovers : []);
      setSource(data.source || 'plat.college_cadm_handovers');
    })();
  }, []);

  return (
    <IadmPageLayout deskKey="handover" testId="iadm03-handover-desk" backHref="/platform/identity">
      <p className="text-xs text-cx-muted">Source: {source} (read-only; no emails or credentials)</p>
      {err && <div className="rounded border border-red-300 bg-red-50 p-3 text-sm text-red-800" data-testid="iadm03-handover-err">{err}</div>}
      <div className={cn(iadmDeskSectionClass, 'overflow-x-auto')}>
        <table className="min-w-full divide-y divide-slate-200 text-left text-xs" data-testid="iadm03-handover-table">
          <thead className="bg-slate-50 uppercase text-slate-600">
            <tr>
              <th className="px-3 py-2">Institute</th>
              <th className="px-3 py-2">First Admin Ref</th>
              <th className="px-3 py-2">Appointed By Ref</th>
              <th className="px-3 py-2">Status</th>
              <th className="px-3 py-2">CADM-02 Accepted</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {handovers.map((h) => (
              <tr key={h.id}>
                <td className="px-3 py-2">{h.tenantCode || h.tenantId}</td>
                <td className="px-3 py-2 font-mono">{h.firstAdminUserRef || '—'}</td>
                <td className="px-3 py-2 font-mono">{h.appointedByRef || '—'}</td>
                <td className="px-3 py-2 font-semibold">{h.status}</td>
                <td className="px-3 py-2">{h.cadm02AcceptedAt || (h.cadm02Interim ? 'INTERIM' : 'PENDING')}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </IadmPageLayout>
  );
}
