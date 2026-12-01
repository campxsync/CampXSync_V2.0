'use client';

import { useEffect, useState } from 'react';
import { useParams } from 'next/navigation';
import Link from 'next/link';
import { UsersDeskChrome } from '../users-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';

export default function CollegeUserDetailPage() {
  const params = useParams();
  const userId = String(params?.id || '');
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [body, setBody] = useState<unknown>(null);

  useEffect(() => {
    if (!userId) return;
    void (async () => {
      setLoading(true);
      try {
        const res = await fetch(`/api/college/users?view=detail&userId=${encodeURIComponent(userId)}`, {
          cache: 'no-store',
        });
        const json = await res.json().catch(() => ({}));
        if (!res.ok) {
          setError(String(json.detail || 'User administration service is not ready yet'));
          setBody(null);
          return;
        }
        setBody(json);
        setError(null);
      } catch {
        setError('User administration service is not ready yet');
        setBody(null);
      } finally {
        setLoading(false);
      }
    })();
  }, [userId]);

  return (
    <UsersDeskChrome deskKey="users-detail">
      <section data-testid="cadm02-user-detail" className={`${collegeDeskSectionClass} space-y-3 p-4`}>
        <p className="text-sm text-slate-600">Account id: {userId || '—'}</p>
        <Link
          href={`/college/users/${encodeURIComponent(userId)}/action`}
          className="inline-block text-sm text-[#1F6FEB] underline"
          data-testid="cadm02-open-action"
        >
          Account action
        </Link>
        {loading && <p data-testid="cadm02-state-loading">Loading…</p>}
        {!loading && error && <p data-testid="cadm02-state-unavailable">{error}</p>}
        {!loading && !error && body != null ? (
          <pre className="text-xs whitespace-pre-wrap">{JSON.stringify(body, null, 2)}</pre>
        ) : null}
      </section>
    </UsersDeskChrome>
  );
}
