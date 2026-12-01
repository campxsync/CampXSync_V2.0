'use client';

import { useEffect, useState } from 'react';
import { UsersDeskChrome } from '../users-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';

export default function CollegeUsersHistoryPage() {
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [items, setItems] = useState<unknown[]>([]);

  useEffect(() => {
    void (async () => {
      setLoading(true);
      try {
        const res = await fetch('/api/college/users?view=history', { cache: 'no-store' });
        const body = await res.json().catch(() => ({}));
        if (!res.ok) {
          setError(String(body.detail || 'User administration service is not ready yet'));
          setItems([]);
          return;
        }
        const rows = Array.isArray(body.items) ? body.items : [];
        setItems(rows);
        setError(null);
      } catch {
        setError('User administration service is not ready yet');
        setItems([]);
      } finally {
        setLoading(false);
      }
    })();
  }, []);

  return (
    <UsersDeskChrome deskKey="users-history">
      <section data-testid="cadm02-history" className={`${collegeDeskSectionClass} p-4 space-y-2`}>
        <p className="text-xs text-slate-500">Audit references and field names only — no personal values.</p>
        {loading && <p data-testid="cadm02-state-loading">Loading…</p>}
        {!loading && error && <p data-testid="cadm02-state-unavailable">{error}</p>}
        {!loading && !error && items.length === 0 && (
          <p data-testid="cadm02-history-empty">No history rows in scope yet.</p>
        )}
        {!loading && !error && items.length > 0 && (
          <pre className="text-xs whitespace-pre-wrap">{JSON.stringify(items, null, 2)}</pre>
        )}
      </section>
    </UsersDeskChrome>
  );
}
