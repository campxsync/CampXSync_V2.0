'use client';

import { useEffect, useState } from 'react';
import { useParams } from 'next/navigation';
import Link from 'next/link';
import { UsersDeskChrome } from '../users-shell';
import { collegeDeskSectionClass } from '../../college-desk-chrome';

type DetailPayload = {
  collegeName?: string | null;
  collegeId?: string;
  viewerPosture?: string;
  viewerReadOnly?: boolean;
  account?: Record<string, unknown>;
  directory?: Record<string, unknown>;
  roles?: {
    assignedRoleCodes?: string[];
    hasApplicationAccess?: boolean;
    accessMessage?: string;
    roleAssignmentAvailable?: boolean;
  };
  detail?: string;
};

function field(label: string, value: unknown) {
  return (
    <div className="grid grid-cols-[8rem_1fr] gap-2 text-sm">
      <dt className="text-slate-500">{label}</dt>
      <dd className="text-slate-900 break-all">{value == null || value === '' ? '—' : String(value)}</dd>
    </div>
  );
}

export default function CollegeUserDetailPage() {
  const params = useParams();
  const userId = String(params?.id || '');
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [body, setBody] = useState<DetailPayload | null>(null);

  useEffect(() => {
    if (!userId) return;
    void (async () => {
      setLoading(true);
      try {
        const res = await fetch(`/api/college/users?view=detail&userId=${encodeURIComponent(userId)}`, {
          cache: 'no-store',
        });
        const json = (await res.json().catch(() => ({}))) as DetailPayload;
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

  const roles = body?.roles?.assignedRoleCodes || [];
  const noAccess = body?.roles?.hasApplicationAccess === false;
  const readOnly = body?.viewerReadOnly === true;

  return (
    <UsersDeskChrome
      deskKey="users-detail"
      collegeName={body?.collegeName}
      collegeId={body?.collegeId}
      viewerPosture={body?.viewerPosture}
      administrationAvailable
      showAdminLinks={!readOnly}
      readOnly={readOnly}
    >
      <section data-testid="cadm02-user-detail" className={`${collegeDeskSectionClass} space-y-4 p-4`}>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <p className="text-sm text-slate-600">Account id: {userId || '—'}</p>
          {!readOnly ? (
            <Link
              href={`/college/users/${encodeURIComponent(userId)}/action`}
              className="inline-block text-sm text-[#1F6FEB] underline"
              data-testid="cadm02-open-action"
            >
              Account action
            </Link>
          ) : null}
        </div>

        {loading && <p data-testid="cadm02-state-loading">Loading…</p>}
        {!loading && error && <p data-testid="cadm02-state-unavailable">{error}</p>}

        {!loading && !error && body && (
          <>
            <section data-testid="cadm02-detail-account" className="space-y-2 rounded border border-slate-200 bg-white p-3">
              <h2 className="text-sm font-medium text-slate-800">Account</h2>
              <dl className="space-y-1">
                {field('Email', body.account?.email)}
                {field('Username', body.account?.username)}
                {field('Status', body.account?.status)}
                {field('Version', body.account?.rowVersion)}
              </dl>
              <p className="text-xs text-slate-500" data-testid="cadm02-detail-no-secrets">
                Passwords, tokens and invitation secrets are never shown.
              </p>
            </section>

            <section data-testid="cadm02-detail-directory" className="space-y-2 rounded border border-slate-200 bg-white p-3">
              <h2 className="text-sm font-medium text-slate-800">Directory</h2>
              <dl className="space-y-1">
                {field('Full name', body.directory?.fullName)}
                {field('Department', body.directory?.departmentId)}
                {field('Person', body.directory?.personId)}
                {field('Category', body.directory?.accountCategoryStatus === 'OWNER-OPEN'
                  ? 'Not confirmed (owner-open)'
                  : body.directory?.accountCategory)}
              </dl>
            </section>

            <section data-testid="cadm02-detail-roles" className="space-y-2 rounded border border-slate-200 bg-white p-3">
              <h2 className="text-sm font-medium text-slate-800">Roles & access</h2>
              {noAccess ? (
                <p data-testid="cadm02-detail-no-role" className="text-sm text-amber-950">
                  {body.roles?.accessMessage || 'No application access until a role is assigned.'}
                </p>
              ) : (
                <ul data-testid="cadm02-detail-role-list" className="list-disc pl-5 text-sm text-slate-800">
                  {roles.map((code) => (
                    <li key={code}>{code}</li>
                  ))}
                </ul>
              )}
              <p className="text-xs text-slate-500">Role assignment is not available yet in this release.</p>
            </section>
          </>
        )}
      </section>
    </UsersDeskChrome>
  );
}
