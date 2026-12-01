'use client';

import { useParams } from 'next/navigation';
import { UsersDeskChrome } from '../../users-shell';
import { collegeDeskSectionClass } from '../../../college-desk-chrome';

export default function CollegeUserActionPage() {
  const params = useParams();
  const userId = String(params?.id || '');

  return (
    <UsersDeskChrome deskKey="users-action">
      <section data-testid="cadm02-account-action" className={`${collegeDeskSectionClass} space-y-3 p-4`}>
        <p className="text-sm">Target account: {userId || '—'}</p>
        <p data-testid="cadm02-deactivate-timing" className="text-sm text-slate-600">
          Deactivation takes effect at the next token refresh.
        </p>
        <div className="flex gap-2">
          <button
            type="button"
            data-testid="cadm02-deactivate"
            className="rounded border border-slate-300 px-3 py-2 text-sm opacity-60"
            disabled
          >
            Deactivate (service not ready)
          </button>
          <button
            type="button"
            data-testid="cadm02-reactivate"
            className="rounded border border-slate-300 px-3 py-2 text-sm opacity-60"
            disabled
          >
            Reactivate (service not ready)
          </button>
        </div>
      </section>
    </UsersDeskChrome>
  );
}
