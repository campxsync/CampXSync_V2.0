'use client';

import { UsersDeskChrome } from '../users-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';

/**
 * CADM-02 S04 shell — invite form chrome only.
 * Mutations land in S4; no password field; no mock submit success.
 */
export default function CollegeUsersInvitePage() {
  return (
    <UsersDeskChrome deskKey="users-invite">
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
    </UsersDeskChrome>
  );
}
