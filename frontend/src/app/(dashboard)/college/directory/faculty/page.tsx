'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { AlertTriangle, ArrowRight } from 'lucide-react';
import { DirectoryShell } from '../directory-shell';

export default function FacultyDirectoryHeldPage() {
  const [statusMessage, setStatusMessage] = useState(
    'HRM-01 Employee Information service is not running in this environment. Faculty directory is held fail-closed.'
  );

  useEffect(() => {
    void (async () => {
      try {
        const res = await fetch('/api/college/directory?view=faculty&search=test', { cache: 'no-store' });
        const body = (await res.json().catch(() => ({}))) as { message?: string };
        if (body.message) setStatusMessage(body.message);
      } catch {
        // Keep fail-closed message
      }
    })();
  }, []);

  return (
    <DirectoryShell
      title="Faculty Directory"
      subtitle="Source: HRM-01 Employee Information · Fail-closed governance posture."
    >
      <div className="space-y-5">
        <div
          data-testid="cadm04-faculty-held-banner"
          className="bg-[#FEF3C7] border border-[#F59E0B] text-[#92400E] rounded p-5 flex items-start gap-3"
        >
          <AlertTriangle className="w-5 h-5 shrink-0 mt-0.5" />
          <div className="space-y-1">
            <h2 className="text-sm font-semibold">Faculty Directory HELD (Fail-Closed)</h2>
            <p className="text-sm">{statusMessage}</p>
            <p className="text-xs">
              Zero fabricated or direct-database records are shown. Faculty stories (US-011, US-018, US-036)
              remain HELD until HRM-01 runtime is deployed and verified.
            </p>
          </div>
        </div>

        <div className="bg-white border border-[#CBD5E1] rounded p-5 space-y-3 opacity-75">
          <label className="block text-xs font-semibold text-[#475569] uppercase">
            Faculty Search (Disabled while HRM-01 is HELD)
          </label>
          <input
            type="text"
            disabled
            placeholder="Faculty lookup disabled until HRM-01 Employee Information service is available"
            className="w-full px-3 py-2 text-sm border border-[#CBD5E1] rounded bg-[#F8FAFC] cursor-not-allowed"
          />
        </div>

        <Link
          href="/college/directory/students"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-[#1F6FEB] hover:underline"
        >
          Go to Active Student Directory <ArrowRight className="w-4 h-4" />
        </Link>
      </div>
    </DirectoryShell>
  );
}
