'use client';

import { useCallback, useEffect, useState } from 'react';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { CollegeDeskShell, collegeDeskSectionClass, getCadmDeskMeta } from '../college-desk-chrome';

type Json = Record<string, unknown>;

type ScreenState = 'loading' | 'loaded' | 'empty' | 'no-delegation' | 'failure' | 'no-access';

function stateIcon(state: string): string {
  if (state === 'College-managed') return '●';
  if (state === 'Inherited from IADM') return '◇';
  if (state === 'Locked by IADM policy') return '■';
  return '○';
}

export default function CollegeProfilePage() {
  const [overview, setOverview] = useState<Json | null>(null);
  const [profile, setProfile] = useState<Json | null>(null);
  const [config, setConfig] = useState<Json | null>(null);
  const [history, setHistory] = useState<Json | null>(null);
  const [colleges, setColleges] = useState<Json[]>([]);
  const [selectedCollegeId, setSelectedCollegeId] = useState<string>('');
  const [selectedSetting, setSelectedSetting] = useState<Json | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [screenState, setScreenState] = useState<ScreenState>('loading');
  const [fault, setFault] = useState<string>('');
  const desk = getCadmDeskMeta('profile');

  const load = useCallback(async (collegeId?: string, faultSwitch?: string) => {
    setScreenState('loading');
    setError(null);
    try {
      const q = new URLSearchParams();
      if (collegeId) q.set('selectedCollegeId', collegeId);
      if (faultSwitch) q.set('fault', faultSwitch);
      const suffix = q.toString() ? `&${q.toString()}` : '';
      const [o, p, c] = await Promise.all([
        fetch(`/api/college/profile?view=overview${suffix}`, { cache: 'no-store' }),
        fetch(`/api/college/profile?view=profile${suffix}`, { cache: 'no-store' }),
        fetch(`/api/college/profile?view=effective-config${suffix}`, { cache: 'no-store' }),
      ]);
      const ob = await o.json();
      const pb = await p.json();
      const cb = await c.json();
      if (o.status === 403 || p.status === 403) {
        setScreenState('no-access');
        setError(String(ob.detail || pb.detail || 'You cannot open that college.'));
        return;
      }
      if (!o.ok) throw new Error(ob.detail || 'Could not load college overview.');
      if (!p.ok) throw new Error(pb.detail || 'Could not load college profile.');
      if (!c.ok) throw new Error(cb.detail || 'Could not load effective configuration.');
      setOverview(ob);
      setProfile(pb);
      setConfig(cb);
      if (ob.showCollegeSelector) {
        const colRes = await fetch(`/api/college/profile?view=colleges${suffix}`, { cache: 'no-store' });
        const colBody = await colRes.json();
        if (colRes.ok && Array.isArray(colBody.items)) {
          setColleges(colBody.items as Json[]);
        }
      } else {
        setColleges([]);
      }
      if (ob.canViewHistory) {
        const hRes = await fetch(`/api/college/profile?view=history${suffix}`, { cache: 'no-store' });
        const hb = await hRes.json();
        if (hRes.ok) setHistory(hb);
        else setHistory(null);
      } else {
        setHistory(null);
      }
      const items = Array.isArray(cb.items) ? (cb.items as Json[]) : [];
      if (items.length === 0) setScreenState('empty');
      else if (cb.noDelegatedSettingsAvailable || cb.contractPending) setScreenState('no-delegation');
      else setScreenState('loaded');
    } catch (e) {
      setScreenState('failure');
      setError(e instanceof Error ? e.message : 'College Profile could not load. Try again.');
    }
  }, []);

  useEffect(() => {
    void load(selectedCollegeId || undefined, fault || undefined);
  }, [load, selectedCollegeId, fault]);

  const items = Array.isArray(config?.items) ? (config!.items as Json[]) : [];
  const historyItems = Array.isArray(history?.items) ? (history!.items as Json[]) : [];
  const fields = Array.isArray(profile?.fields) ? (profile!.fields as Json[]) : [];

  return (
    <CollegeDeskShell className="p-6" data-testid="cadm01-college-desk">
      <DeskPageHeader title={desk.title} description={desk.description} />

      <div className="mb-4 flex flex-wrap gap-2" data-testid="cadm01-fault-switch">
        <label className="text-xs text-cx-muted">
          DEV fault switch{' '}
          <select
            className="ml-1 border border-cx-line bg-transparent px-2 py-1 text-sm"
            value={fault}
            onChange={(e) => setFault(e.target.value)}
            data-testid="cadm01-fault-select"
          >
            <option value="">none</option>
            <option value="service">service failure</option>
          </select>
        </label>
      </div>

      {overview?.showCollegeSelector && (
        <section className={`${collegeDeskSectionClass} mb-4 p-4`} data-testid="cadm01-college-selector">
          <label className="text-xs text-cx-muted">
            Institute colleges (View only)
            <select
              className="mt-1 block w-full max-w-md border border-cx-line bg-transparent px-3 py-2 text-sm"
              value={selectedCollegeId}
              onChange={(e) => setSelectedCollegeId(e.target.value)}
              data-testid="cadm01-college-select"
            >
              <option value="">Default college</option>
              {colleges.map((c) => (
                <option key={String(c.collegeId)} value={String(c.collegeId)}>
                  {String(c.collegeName)} ({String(c.collegeCode)})
                </option>
              ))}
            </select>
          </label>
          <p className="mt-2 text-sm text-cx-muted">Choosing a college never grants edit.</p>
        </section>
      )}

      {screenState === 'loading' && (
        <p className="animate-pulse text-cx-muted" data-testid="cadm01-loading">
          Loading college profile…
        </p>
      )}
      {screenState === 'failure' && (
        <p data-testid="cadm01-error" className="text-sm">
          {error} Next: reload the page or contact your institute administrator.
        </p>
      )}
      {screenState === 'no-access' && (
        <p data-testid="cadm01-no-access" className="text-sm">
          {error || 'No access to that college.'}
        </p>
      )}

      {overview && screenState !== 'loading' && screenState !== 'failure' && (
        <section className={`${collegeDeskSectionClass} mb-4 grid gap-3 p-4 md:grid-cols-3`} data-testid="cadm01-overview">
          <div>
            <div className="text-xs text-cx-muted">Active college</div>
            <div className="font-medium" data-testid="cadm01-college-name">
              {String(overview.collegeName || '—')}
            </div>
            <div className="text-sm text-cx-muted">{String(overview.collegeCode || '—')}</div>
          </div>
          <div>
            <div className="text-xs text-cx-muted">Role posture</div>
            <div className="font-medium" data-testid="cadm01-role-posture">
              {String(overview.posture || overview.roleLabel || '—')}
            </div>
            <div className="text-sm text-cx-muted">{String(overview.roleLabel || '—')}</div>
          </div>
          <div>
            <div className="text-xs text-cx-muted">Delegation</div>
            <div className="font-medium" data-testid="cadm01-delegation-state">
              {String(overview.delegationState || '—')}
            </div>
            <div className="text-sm text-cx-muted">
              Contract pending — edits blocked until IADM confirms delegation.
            </div>
          </div>
          <nav className="md:col-span-3 flex flex-wrap gap-4 text-sm" data-testid="cadm01-overview-links">
            <a href="#cadm01-profile">Profile</a>
            <a href="#cadm01-effective-config">Effective configuration</a>
            {overview.canViewHistory ? <a href="#cadm01-history">Change history</a> : null}
          </nav>
        </section>
      )}

      {profile && screenState !== 'loading' && screenState !== 'failure' && (
        <section id="cadm01-profile" className={`${collegeDeskSectionClass} mb-4 p-4`} data-testid="cadm01-profile">
          <h2 className="mb-3 text-lg font-medium">College profile</h2>
          <dl className="grid gap-3 md:grid-cols-2">
            <div>
              <dt className="text-xs text-cx-muted">Display name</dt>
              <dd data-testid="cadm01-field-displayName">{String(profile.displayName || '—')}</dd>
            </div>
            <div>
              <dt className="text-xs text-cx-muted">Legal name</dt>
              <dd>{String(profile.legalName || '—')}</dd>
            </div>
            <div>
              <dt className="text-xs text-cx-muted">Email</dt>
              <dd>{String(profile.email || '—')}</dd>
            </div>
            <div>
              <dt className="text-xs text-cx-muted">Phone</dt>
              <dd>{String(profile.phone || '—')}</dd>
            </div>
            <div>
              <dt className="text-xs text-cx-muted">Website</dt>
              <dd>{String(profile.website || '—')}</dd>
            </div>
            <div>
              <dt className="text-xs text-cx-muted">Affiliating university</dt>
              <dd>{String(profile.affiliatingUniversity || '—')}</dd>
            </div>
          </dl>
          <ul className="mt-3 space-y-1 text-sm" data-testid="cadm01-field-meta">
            {fields.map((f) => (
              <li key={String(f.name)}>
                {String(f.name)} — {String(f.requiredness)} / {String(f.editability)} ({String(f.state)})
              </li>
            ))}
          </ul>
          <p className="mt-3 text-sm text-cx-muted" data-testid="cadm01-profile-readonly-reason">
            {String(profile.editableReason || 'Read only')}
          </p>
        </section>
      )}

      {config && screenState !== 'loading' && screenState !== 'failure' && (
        <section
          id="cadm01-effective-config"
          className={`${collegeDeskSectionClass} mb-4 p-4`}
          data-testid="cadm01-effective-config"
        >
          <h2 className="mb-3 text-lg font-medium">Effective configuration</h2>
          {screenState === 'no-delegation' && (
            <p className="mb-3 text-sm" data-testid="cadm01-no-delegation">
              No delegated settings available — IADM college-delegation contract pending. Every setting shows
              Unavailable / delegation not confirmed.
            </p>
          )}
          {screenState === 'empty' && (
            <p data-testid="cadm01-config-empty">No configuration items returned.</p>
          )}
          <div className="overflow-x-auto">
            <table className="min-w-full text-left text-sm">
              <thead className="border-b border-cx-line/80 text-cx-muted">
                <tr>
                  <th className="px-3 py-2">Key</th>
                  <th className="px-3 py-2">Value</th>
                  <th className="px-3 py-2">Source</th>
                  <th className="px-3 py-2">Scope</th>
                  <th className="px-3 py-2">Version</th>
                  <th className="px-3 py-2">State</th>
                </tr>
              </thead>
              <tbody>
                {items.map((item) => (
                  <tr
                    key={String(item.key)}
                    className="cursor-pointer border-b last:border-0"
                    data-testid={`cadm01-setting-${String(item.key)}`}
                    onClick={() => setSelectedSetting(item)}
                  >
                    <td className="px-3 py-2 font-medium">{String(item.key)}</td>
                    <td className="px-3 py-2">{String(item.effectiveValue ?? '—')}</td>
                    <td className="px-3 py-2">{String(item.source || '—')}</td>
                    <td className="px-3 py-2">{String(item.scope || '—')}</td>
                    <td className="px-3 py-2">{String(item.version ?? 'not supplied')}</td>
                    <td className="px-3 py-2">
                      <span aria-hidden="true">{stateIcon(String(item.state || ''))}</span>{' '}
                      {String(item.state || '—')}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {selectedSetting && (
            <aside className="mt-4 border-t border-cx-line/60 pt-3 text-sm" data-testid="cadm01-setting-detail">
              <h3 className="font-medium">{String(selectedSetting.key)}</h3>
              <p>{String(selectedSetting.reason || 'Local editing is unavailable.')}</p>
              <p className="text-cx-muted">
                Contact your institute administrator — owning IADM process route not yet published for this
                item.
              </p>
              <p className="mt-2">No edit or override control is available.</p>
            </aside>
          )}
        </section>
      )}

      {overview?.canViewHistory && history && (
        <section id="cadm01-history" className={`${collegeDeskSectionClass} p-4`} data-testid="cadm01-history">
          <h2 className="mb-3 text-lg font-medium">Change history</h2>
          <p className="mb-2 text-sm text-cx-muted">{String(history.source || '')}</p>
          {historyItems.length === 0 ? (
            <p data-testid="cadm01-history-empty">No CADM-01 audit events yet.</p>
          ) : (
            <ul className="space-y-2 text-sm">
              {historyItems.map((h, idx) => (
                <li key={String(h.auditReference || idx)} data-testid={`cadm01-history-row-${idx}`}>
                  {String(h.time || '—')} · {String(h.item || '—')} · {String(h.outcome || '—')} · ref{' '}
                  {String(h.auditReference || '—')}
                </li>
              ))}
            </ul>
          )}
        </section>
      )}
    </CollegeDeskShell>
  );
}
