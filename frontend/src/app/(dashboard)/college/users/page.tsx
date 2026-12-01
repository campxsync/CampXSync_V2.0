'use client';

import { useEffect, useState } from 'react';
import { UsersDeskChrome } from './users-shell';
import { collegeDeskSectionClass } from '../college-desk-chrome';

/**
 * CADM-02 S01 shell — User Administration Overview.
 * No mock users; waits for gateway /api/v1/cadm/02.
 */
export default function CollegeUsersOverviewPage() {
  const [state, setState] = useState<'loading' | 'unavailable' | 'loaded'>('loading');
  const [detail, setDetail] = useState<string>('Loading…');

  useEffect(() => {
    void (async () => {
      try {
        const res = await fetch('/api/college/users?view=overview', { cache: 'no-store' });
        const body = await res.json().catch(() => ({}));
        if (!res.ok) {
          setState('unavailable');
          setDetail(String(body.detail || 'User administration service is not ready yet'));
          return;
        }
        setState('loaded');
        setDetail(JSON.stringify(body));
      } catch {
        setState('unavailable');
        setDetail('User administration service is not ready yet');
      }
    })();
  }, []);

  return (
    <UsersDeskChrome
      deskKey="users"
      banner={
        <div
          data-testid="cadm02-role-assignment-unavailable"
          className={`${collegeDeskSectionClass} border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-950`}
        >
          Role assignment is not available yet.
        </div>
      }
    >
      <section data-testid="cadm02-overview" className={`${collegeDeskSectionClass} space-y-2 p-4`}>
        {state === 'loading' && <p data-testid="cadm02-state-loading">Loading…</p>}
        {state === 'unavailable' && (
          <p data-testid="cadm02-state-unavailable">{detail}</p>
        )}
        {state === 'loaded' && <pre className="text-xs whitespace-pre-wrap">{detail}</pre>}
      </section>
    </UsersDeskChrome>
  );
}
