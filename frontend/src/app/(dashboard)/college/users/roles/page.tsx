'use client';

import { UsersDeskChrome } from '../users-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';

export default function CollegeUsersRolesPage() {
  return (
    <UsersDeskChrome deskKey="users-roles">
      <section
        data-testid="cadm02-roles-unavailable"
        className={`${collegeDeskSectionClass} border-amber-200 bg-amber-50 p-4 text-sm text-amber-950`}
      >
        <h2 className="font-semibold text-base mb-1">Role assignment is not available yet.</h2>
        <p>Release 2 shell only. CADM-03 is required before role requests can be submitted.</p>
      </section>
    </UsersDeskChrome>
  );
}
