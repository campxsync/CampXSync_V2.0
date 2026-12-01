'use client';

import { useEffect, useState } from 'react';
import { UsersDeskChrome } from '../users-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';

/**
 * CADM-02 S04 shell — invite form chrome.
 * Mutations land in S4; read-only roles never see a live submit control (US-018).
 */
export default function CollegeUsersInvitePage() {
  const [readOnly, setReadOnly] = useState(false);
  const [collegeName, setCollegeName] = useState<string | null>(null);
  const [posture, setPosture] = useState<string | undefined>();

  useEffect(() => {
    void (async () => {
      try {
        const res = await fetch('/api/college/users?view=overview', { cache: 'no-store' });
        const body = await res.json().catch(() => ({}));
        if (res.ok) {
          setReadOnly(body.viewerReadOnly === true);
          setCollegeName(body.collegeName || null);
          setPosture(body.viewerPosture);
        }
      } catch {
        /* keep defaults */
      }
    })();
  }, []);

  return (
    <UsersDeskChrome
      deskKey="users-invite"
      collegeName={collegeName}
      viewerPosture={posture}
      readOnly={readOnly}
      showAdminLinks={!readOnly}
    >
      {readOnly ? (
        <section
          data-testid="cadm02-invite-readonly"
          className={`${collegeDeskSectionClass} space-y-2 p-4 text-sm text-slate-700`}
        >
          <p>Invite is not available for your role.</p>
          <p className="text-xs text-slate-500">View-only access — no create or edit controls.</p>
        </section>
      ) : (
        <form
          data-testid="cadm02-invite-form"
          className={`${collegeDeskSectionClass} space-y-4 p-4`}
          onSubmit={(e) => {
            e.preventDefault();
          }}
        >
          <label className="block text-sm">
            <span className="text-slate-600">Full name</span>
            <input
              data-testid="cadm02-invite-name"
              name="name"
              className="mt-1 w-full rounded border border-slate-200 px-3 py-2 text-sm"
              autoComplete="off"
            />
          </label>
          <label className="block text-sm">
            <span className="text-slate-600">Email</span>
            <input
              data-testid="cadm02-invite-email"
              name="email"
              type="email"
              className="mt-1 w-full rounded border border-slate-200 px-3 py-2 text-sm"
              autoComplete="off"
            />
          </label>
          <label className="block text-sm">
            <span className="text-slate-600">Category</span>
            <select
              data-testid="cadm02-invite-category"
              name="category"
              className="mt-1 w-full rounded border border-slate-200 px-3 py-2 text-sm"
              defaultValue="staff"
            >
              <option value="staff">Staff</option>
              <option value="faculty">Faculty</option>
            </select>
          </label>
          <p className="text-xs text-slate-500">No password field. Invite submit wires in S4.</p>
          <button
            type="submit"
            data-testid="cadm02-invite-submit"
            className="rounded bg-[#1F6FEB] px-3 py-2 text-sm text-white opacity-60"
            disabled
          >
            Invite (service not ready)
          </button>
        </form>
      )}
    </UsersDeskChrome>
  );
}
