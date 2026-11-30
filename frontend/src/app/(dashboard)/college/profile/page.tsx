'use client';

import { useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  ChevronRight,
  Clock3,
  FileClock,
  GitBranch,
  Info,
  Landmark,
  Lock,
  Save,
  Settings2,
  ShieldAlert,
  ShieldCheck,
  SlidersHorizontal,
} from 'lucide-react';
import { Badge } from '@/components/ui/badge';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { ChangeResultPanel, type SaveResult } from '@/components/cadm/ChangeResultPanel';
import { CollegeDeskShell, collegeDeskSectionClass, getCadmDeskMeta } from '../college-desk-chrome';

type Json = Record<string, unknown>;

type ScreenState = 'loading' | 'loaded' | 'empty' | 'no-delegation' | 'failure' | 'no-access';

function clientValidate(field: string, value: string): string | null {
  const v = value.trim();
  if (!v) return null;
  if (field === 'email' && !/^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(v)) {
    return 'Enter a valid email address (DEFAULT format check).';
  }
  if (field === 'website' && !/^https?:\/\/[A-Za-z0-9][A-Za-z0-9.\-]*(\.[A-Za-z]{2,})?(:[0-9]+)?(\/\S*)?$/i.test(v)) {
    return 'Website must start with http:// or https:// (DEFAULT format check).';
  }
  if (field === 'phone') {
    const digits = v.replace(/[^0-9]/g, '');
    if (digits.length < 7 || digits.length > 20) return 'Phone must contain 7–20 digits (DEFAULT format check).';
    if (!/^[0-9+()\-.\s]+$/.test(v)) return 'Phone may only include digits, spaces, +, -, ., and parentheses.';
  }
  return null;
}

function stateIcon(state: string): string {
  if (state === 'College-managed') return '●';
  if (state === 'Inherited from IADM') return '◇';
  if (state === 'Locked by IADM policy') return '■';
  return '○';
}

function stateTone(state: string): { label: string; status: string; icon: typeof ShieldCheck } {
  if (state === 'College-managed') return { label: state, status: 'APPROVED', icon: ShieldCheck };
  if (state === 'Inherited from IADM') return { label: state, status: 'OPEN', icon: GitBranch };
  if (state === 'Locked by IADM policy') return { label: state, status: 'LOCKED', icon: Lock };
  return { label: state || 'Unavailable / delegation not confirmed', status: 'PENDING', icon: ShieldAlert };
}

function surfaceClass(screenState: ScreenState): string {
  if (screenState === 'failure' || screenState === 'no-access') {
    return 'border-[color:var(--cx-danger)]/25 bg-[var(--danger-bg)]/70';
  }
  if (screenState === 'no-delegation') {
    return 'border-[color:var(--cx-warn)]/25 bg-[var(--warn-bg)]/70';
  }
  return collegeDeskSectionClass;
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
  const [draft, setDraft] = useState<{ website: string; email: string; phone: string }>({
    website: '',
    email: '',
    phone: '',
  });
  const [dirty, setDirty] = useState(false);
  const [savingField, setSavingField] = useState<string | null>(null);
  const [saveResult, setSaveResult] = useState<SaveResult | null>(null);
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [revealHistoryValues, setRevealHistoryValues] = useState(false);
  const desk = getCadmDeskMeta('profile');

  const load = useCallback(async (collegeId?: string, faultSwitch?: string, revealValues?: boolean) => {
    setScreenState('loading');
    setError(null);
    try {
      const q = new URLSearchParams();
      if (collegeId) q.set('selectedCollegeId', collegeId);
      if (faultSwitch) q.set('fault', faultSwitch);
      if (revealValues) q.set('revealValues', 'true');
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
      setDraft({
        website: String(pb.website || ''),
        email: String(pb.email || ''),
        phone: String(pb.phone || ''),
      });
      setDirty(false);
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
      if (faultSwitch === 'empty' || (items.length === 0 && !cb.noDelegatedSettingsAvailable && !cb.contractPending)) {
        setScreenState('empty');
      } else if (cb.noDelegatedSettingsAvailable) {
        setScreenState('no-delegation');
      } else if (items.length === 0) {
        setScreenState('empty');
      } else {
        setScreenState('loaded');
      }
    } catch (e) {
      setScreenState('failure');
      setError(e instanceof Error ? e.message : 'College Profile could not load. Try again.');
    }
  }, []);

  useEffect(() => {
    void load(selectedCollegeId || undefined, fault || undefined, revealHistoryValues);
  }, [load, selectedCollegeId, fault, revealHistoryValues]);

  useEffect(() => {
    const onBeforeUnload = (e: BeforeUnloadEvent) => {
      if (!dirty) return;
      e.preventDefault();
      e.returnValue = '';
    };
    window.addEventListener('beforeunload', onBeforeUnload);
    return () => window.removeEventListener('beforeunload', onBeforeUnload);
  }, [dirty]);

  const fieldEditable = (name: string) => {
    const meta = (Array.isArray(profile?.fields) ? (profile!.fields as Json[]) : []).find(
      (f) => String(f.name) === name
    );
    return String(meta?.editability || '') === 'editable';
  };

  const saveField = async (field: 'website' | 'email' | 'phone') => {
    const value = draft[field];
    const localErr = clientValidate(field, value);
    if (localErr) {
      setFieldError(localErr);
      setSaveResult({
        outcome: 'validation',
        field,
        newValue: value,
        message: localErr,
        code: 'CADM01_VALIDATION',
      });
      return;
    }
    setFieldError(null);
    setSavingField(field);
    try {
      const q = new URLSearchParams();
      if (fault) q.set('fault', fault);
      const res = await fetch(`/api/college/profile${q.toString() ? `?${q}` : ''}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          field,
          value,
          expectedVersion: profile?.currentVersion ?? null,
          selectedCollegeId: selectedCollegeId || undefined,
        }),
      });
      const body = (await res.json()) as SaveResult;
      setSaveResult(body);
      if (body.saved) {
        setDirty(false);
        await load(selectedCollegeId || undefined, fault || undefined, revealHistoryValues);
      }
    } catch {
      setSaveResult({
        outcome: 'technical',
        field,
        message: 'College Profile could not complete this action.',
        code: 'CADM01_SERVICE_UNAVAILABLE',
      });
    } finally {
      setSavingField(null);
    }
  };

  const items = Array.isArray(config?.items) ? (config!.items as Json[]) : [];
  const historyItems = Array.isArray(history?.items) ? (history!.items as Json[]) : [];
  const fields = Array.isArray(profile?.fields) ? (profile!.fields as Json[]) : [];
  const overviewLinks = [
    { href: '#cadm01-profile', label: 'Profile' },
    { href: '#cadm01-effective-config', label: 'Effective configuration' },
    ...(overview?.canViewHistory ? [{ href: '#cadm01-history', label: 'Change history' }] : []),
  ];

  return (
    <CollegeDeskShell className="p-6" data-testid="cadm01-college-desk">
      <DeskPageHeader
        title={desk.title}
        description={desk.description}
      />
      <div className="mb-4 flex flex-wrap items-center gap-2" data-testid="cadm01-fault-switch">
        <Badge status={overview?.canEditProfile ? 'APPROVED' : 'PENDING'} className="gap-1 normal-case tracking-normal">
          <Clock3 className="h-3.5 w-3.5" />
          {overview?.canEditProfile ? 'Delegated edits available' : 'No active profile delegation'}
        </Badge>
        <label className="flex items-center gap-2 rounded-xl border border-cx-line/80 bg-white/90 px-3 py-2 text-xs text-cx-muted shadow-sm">
          <SlidersHorizontal className="h-3.5 w-3.5 text-cx-primary" />
          DEV fault switch
          <select
            className="rounded-lg border border-cx-line bg-cx-surface px-2 py-1 text-sm text-cx-ink outline-none"
            value={fault}
            onChange={(e) => setFault(e.target.value)}
            data-testid="cadm01-fault-select"
          >
            <option value="">none</option>
            <option value="empty">empty state</option>
            <option value="no-access">no access</option>
            <option value="service">service failure</option>
            <option value="stale-version">stale version conflict</option>
            <option value="audit-unavailable">audit unavailable</option>
          </select>
        </label>
        {dirty && (
          <p className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-1.5 text-xs text-cx-ink" data-testid="cadm01-unsaved-warning">
            You have unsaved profile changes. Leaving this page will discard them.
          </p>
        )}
      </div>

      {saveResult && (
        <ChangeResultPanel
          result={saveResult}
          onDismiss={() => setSaveResult(null)}
          onReload={() => void load(selectedCollegeId || undefined, fault || undefined, revealHistoryValues)}
        />
      )}

      {Boolean(overview?.showCollegeSelector) && (
        <section className={`${collegeDeskSectionClass} mb-4 p-4`} data-testid="cadm01-college-selector">
          <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
            <div className="space-y-1">
              <p className="font-mono text-[10px] font-bold uppercase tracking-[0.18em] text-cx-muted">
                Institution view only
              </p>
              <h2 className="font-display text-lg font-semibold text-cx-ink">College selector limited to your institute</h2>
              <p className="max-w-2xl text-sm text-cx-muted">
                Choosing a college updates read-only scope only. It never grants edit authority in CADM-01.
              </p>
            </div>
            <label className="w-full max-w-md text-xs text-cx-muted">
              Institute colleges (View only)
              <select
                className="mt-1 block w-full rounded-xl border border-cx-line bg-cx-surface px-3 py-2.5 text-sm text-cx-ink shadow-sm"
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
          </div>
        </section>
      )}

      {screenState === 'loading' && (
        <section className={`${collegeDeskSectionClass} overflow-hidden p-5`} data-testid="cadm01-loading">
          <div className="grid gap-4 lg:grid-cols-[1.4fr_0.9fr]">
            <div className="space-y-3">
              <div className="h-4 w-32 animate-pulse rounded bg-cx-line/70" />
              <div className="h-10 w-72 animate-pulse rounded-xl bg-cx-line/70" />
              <div className="h-4 w-full max-w-2xl animate-pulse rounded bg-cx-line/60" />
              <div className="grid gap-3 sm:grid-cols-3">
                {Array.from({ length: 3 }).map((_, index) => (
                  <div key={index} className="rounded-2xl border border-cx-line/70 bg-cx-surface p-4 shadow-sm">
                    <div className="h-3 w-24 animate-pulse rounded bg-cx-line/70" />
                    <div className="mt-3 h-7 w-32 animate-pulse rounded bg-cx-line/70" />
                    <div className="mt-2 h-3 w-full animate-pulse rounded bg-cx-line/60" />
                  </div>
                ))}
              </div>
            </div>
            <div className="rounded-2xl border border-cx-line/70 bg-cx-surface/80 p-5 shadow-sm">
              <div className="h-4 w-28 animate-pulse rounded bg-cx-line/70" />
              <div className="mt-3 h-20 animate-pulse rounded-2xl bg-cx-line/60" />
              <div className="mt-3 h-3 w-full animate-pulse rounded bg-cx-line/60" />
              <div className="mt-2 h-3 w-5/6 animate-pulse rounded bg-cx-line/60" />
            </div>
          </div>
        </section>
      )}
      {screenState === 'failure' && (
        <section className={`${surfaceClass(screenState)} rounded-2xl p-5`} data-testid="cadm01-error">
          <div className="flex items-start gap-3">
            <div className="rounded-2xl bg-white/80 p-2 text-cx-danger shadow-sm">
              <AlertCircle className="h-5 w-5" />
            </div>
            <div className="space-y-1">
              <h2 className="font-display text-lg font-semibold text-cx-ink">Service unavailable</h2>
              <p className="text-sm text-cx-ink">{error}</p>
              <p className="text-sm text-cx-muted">
                Safe next step: reload the page or contact your institute administrator.
              </p>
            </div>
          </div>
        </section>
      )}
      {screenState === 'no-access' && (
        <section className={`${surfaceClass(screenState)} rounded-2xl p-5`} data-testid="cadm01-no-access">
          <div className="flex items-start gap-3">
            <div className="rounded-2xl bg-white/80 p-2 text-cx-danger shadow-sm">
              <Lock className="h-5 w-5" />
            </div>
            <div className="space-y-1">
              <h2 className="font-display text-lg font-semibold text-cx-ink">College scope not granted</h2>
              <p className="text-sm text-cx-ink">{error || 'No access to that college.'}</p>
              <p className="text-sm text-cx-muted">CADM-01 shows no editable controls when college scope is missing or wrong.</p>
            </div>
          </div>
        </section>
      )}

      {overview && screenState !== 'loading' && screenState !== 'failure' && (
        <section className={`${collegeDeskSectionClass} mb-4 overflow-hidden p-5`} data-testid="cadm01-overview">
          {/* Stitch S01 layout: college header card → dual posture banners → 3-column identity/delegation/nav */}
          <div className="space-y-4">
            <div className="flex flex-wrap items-start justify-between gap-3 rounded-xl border border-cx-line/80 bg-cx-surface px-4 py-3">
              <div className="space-y-1">
                <p className="font-mono text-[10px] font-bold uppercase tracking-[0.18em] text-cx-muted">
                  Active college context
                </p>
                <h2 className="font-display text-2xl font-bold tracking-tight text-cx-ink" data-testid="cadm01-college-name">
                  {String(overview.collegeName || '—')}
                </h2>
                <div className="flex flex-wrap items-center gap-2 text-sm text-cx-muted">
                  <span className="rounded bg-cx-canvas px-2 py-0.5 font-mono text-[11px] font-semibold uppercase tracking-[0.14em] text-cx-primary">
                    {String(overview.collegeCode || '—')}
                  </span>
                  <span>Last updated {String(overview.lastUpdatedAt || 'not supplied')}</span>
                </div>
              </div>
              <Badge status="LOCKED" className="gap-1 normal-case tracking-normal">
                <Lock className="h-3.5 w-3.5" />
                View: read-only desk
              </Badge>
            </div>

            <div className="grid gap-3 lg:grid-cols-2">
              <div className="rounded-xl border border-cx-primary/25 bg-[#EFF6FF] px-4 py-3">
                <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-cx-primary">Active posture</p>
                <p className="mt-1 text-base font-semibold text-cx-ink" data-testid="cadm01-role-posture">
                  {String(overview.roleLabel || overview.posture || '—')}
                </p>
                <p className="mt-1 text-sm text-cx-muted">{String(overview.posture || '—')}</p>
              </div>
              <div className="rounded-xl border border-cx-line bg-slate-50 px-4 py-3">
                <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-cx-muted">Institutional context</p>
                <p className="mt-1 text-base font-semibold text-cx-ink">View only outside explicit IADM delegation</p>
                <p className="mt-1 text-sm text-cx-muted">
                  Principal, Registrar and Institution Admin stay view-only here. Institution Admin labels include “View only”.
                </p>
              </div>
            </div>

            <div className="grid gap-3 md:grid-cols-3">
              <div className="rounded-xl border border-cx-line/80 bg-cx-surface p-4">
                <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-cx-muted">College identity</p>
                <p className="mt-3 font-display text-lg font-semibold text-cx-ink">{String(overview.collegeName || '—')}</p>
                <p className="mt-1 font-mono text-xs text-cx-muted">{String(overview.collegeCode || '—')}</p>
                <p className="mt-3 text-sm text-cx-muted">Context from verified identity and authoritative records.</p>
              </div>
              <div className="rounded-xl border border-amber-200 bg-amber-50/80 p-4">
                <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-cx-muted">Delegation status</p>
                <p className="mt-3 text-lg font-semibold text-cx-ink" data-testid="cadm01-delegation-state">
                  {String(overview.delegationState || '—')}
                </p>
                <p className="mt-1 text-sm text-cx-muted">
                  Website, email and phone are editable only after a live IADM-02 DELEGATED_VALID lookup.
                </p>
              </div>
              <div className="rounded-xl border border-cx-line/80 bg-cx-surface p-4">
                <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-cx-muted">Resource navigation</p>
                <nav className="mt-3 flex flex-col gap-2" data-testid="cadm01-overview-links">
                  {overviewLinks.map((link) => (
                    <a
                      key={link.href}
                      href={link.href}
                      className="inline-flex items-center gap-2 rounded-lg border border-cx-line/80 bg-cx-canvas px-3 py-2 text-sm font-medium text-cx-ink transition hover:border-cx-primary/30 hover:text-cx-primary"
                    >
                      <ChevronRight className="h-4 w-4" />
                      {link.label}
                    </a>
                  ))}
                </nav>
              </div>
            </div>
          </div>

          <Card className="mt-5 border-cx-line/80 bg-cx-surface/90 shadow-sm">
            <CardHeader className="border-b border-cx-line/70">
              <CardTitle>Authority boundary</CardTitle>
              <CardDescription>Visible explanation of why edit controls are unavailable today.</CardDescription>
            </CardHeader>
            <CardContent className="space-y-4">
              <div className="rounded-2xl border border-cx-line/70 bg-cx-canvas p-4">
                <div className="flex items-start gap-3">
                  <div className="rounded-xl bg-[var(--warn-bg)] p-2 text-cx-warn">
                    <Landmark className="h-5 w-5" />
                  </div>
                  <div className="space-y-1">
                    <p className="text-sm font-semibold text-cx-ink">IADM-02 delegation required</p>
                    <p className="text-sm text-cx-muted">
                      Profile writes for website, email and phone require a live DELEGATED_VALID lookup; settings writes stay deferred (US-020).
                    </p>
                  </div>
                </div>
              </div>
              <div className="space-y-3 text-sm">
                <div className="flex items-start gap-3">
                  <ShieldCheck className="mt-0.5 h-4 w-4 text-cx-primary" />
                  <p className="text-cx-muted">Read-only role labels stay explicit, including the Institution Admin view-only posture.</p>
                </div>
                <div className="flex items-start gap-3">
                  <Settings2 className="mt-0.5 h-4 w-4 text-cx-primary" />
                  <p className="text-cx-muted">Effective configuration keeps source, scope, and version visible even when overrides are unavailable.</p>
                </div>
                <div className="flex items-start gap-3">
                  <FileClock className="mt-0.5 h-4 w-4 text-cx-primary" />
                  <p className="text-cx-muted">History appears only for authorized actors and is read from the shared audit search path.</p>
                </div>
              </div>
            </CardContent>
          </Card>
        </section>
      )}

      {profile && screenState !== 'loading' && screenState !== 'failure' && (
        <section id="cadm01-profile" className={`${collegeDeskSectionClass} mb-4`} data-testid="cadm01-profile">
          <Card className="border-0 bg-transparent shadow-none">
            <CardHeader className="border-b border-cx-line/70">
              <CardTitle>College profile</CardTitle>
              <CardDescription>
                Identity fields within CADM-01. Website, email and phone become editable only after a valid IADM-02 delegation.
              </CardDescription>
            </CardHeader>
            <CardContent className="space-y-5">
              <dl className="grid gap-3 md:grid-cols-2 xl:grid-cols-3">
                <div className="rounded-2xl border border-cx-line/70 bg-cx-surface/90 p-4">
                  <dt className="text-xs uppercase tracking-[0.14em] text-cx-muted">Display name</dt>
                  <dd className="mt-2 text-base font-semibold text-cx-ink" data-testid="cadm01-field-displayName">{String(profile.displayName || '—')}</dd>
                </div>
                <div className="rounded-2xl border border-cx-line/70 bg-cx-surface/90 p-4">
                  <dt className="text-xs uppercase tracking-[0.14em] text-cx-muted">Legal name</dt>
                  <dd className="mt-2 text-base font-semibold text-cx-ink">{String(profile.legalName || '—')}</dd>
                </div>
                {(['email', 'phone', 'website'] as const).map((field) => {
                  const editable = fieldEditable(field);
                  return (
                    <div key={field} className="rounded-2xl border border-cx-line/70 bg-cx-surface/90 p-4" data-testid={`cadm01-field-${field}-wrap`}>
                      <dt className="text-xs uppercase tracking-[0.14em] text-cx-muted">{field}</dt>
                      {editable ? (
                        <dd className="mt-2 space-y-2">
                          <input
                            className="w-full rounded-lg border border-cx-line bg-white px-3 py-2 text-sm text-cx-ink"
                            value={draft[field]}
                            data-testid={`cadm01-input-${field}`}
                            onChange={(e) => {
                              setDraft((d) => ({ ...d, [field]: e.target.value }));
                              setDirty(true);
                              setFieldError(null);
                            }}
                          />
                          <button
                            type="button"
                            className="inline-flex items-center gap-1 rounded-lg bg-cx-ink px-3 py-1.5 text-xs font-medium text-white disabled:opacity-50"
                            disabled={savingField === field}
                            data-testid={`cadm01-save-${field}`}
                            onClick={() => void saveField(field)}
                          >
                            <Save className="h-3.5 w-3.5" />
                            {savingField === field ? 'Saving…' : 'Save'}
                          </button>
                        </dd>
                      ) : (
                        <dd className="mt-2 text-base font-semibold text-cx-ink" data-testid={`cadm01-field-${field}`}>
                          {String(profile[field] || '—')}
                        </dd>
                      )}
                    </div>
                  );
                })}
                <div className="rounded-2xl border border-cx-line/70 bg-cx-surface/90 p-4">
                  <dt className="text-xs uppercase tracking-[0.14em] text-cx-muted">Affiliating university</dt>
                  <dd className="mt-2 text-base font-semibold text-cx-ink">{String(profile.affiliatingUniversity || '—')}</dd>
                </div>
              </dl>
              {fieldError && (
                <p className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-sm text-cx-ink" data-testid="cadm01-field-error">
                  {fieldError}
                </p>
              )}
              <p className="text-xs text-cx-muted" data-testid="cadm01-profile-version">
                Current version {String(profile.currentVersion ?? '—')} · DEFAULT validation for website / email / phone
              </p>

              <div className="overflow-hidden rounded-2xl border border-cx-line/70 bg-cx-surface/90 shadow-sm">
                <div className="border-b border-cx-line/70 bg-cx-canvas px-4 py-3">
                  <p className="text-sm font-semibold text-cx-ink">Field posture</p>
                  <p className="text-xs text-cx-muted">Requiredness, editability and delegation state stay explicit for each profile field.</p>
                </div>
                <ul className="divide-y divide-cx-line/70" data-testid="cadm01-field-meta">
                  {fields.map((f) => {
                    const tone = stateTone(String(f.state || ''));
                    const Icon = tone.icon;
                    return (
                      <li key={String(f.name)} className="flex flex-col gap-3 px-4 py-3 lg:flex-row lg:items-center lg:justify-between">
                        <div className="space-y-1">
                          <p className="font-medium text-cx-ink">{String(f.name)}</p>
                          <p className="text-sm text-cx-muted">
                            {String(f.requiredness)} / {String(f.editability)}
                          </p>
                        </div>
                        <Badge status={tone.status} className="w-fit gap-1 normal-case tracking-normal">
                          <Icon className="h-3.5 w-3.5" />
                          {tone.label}
                        </Badge>
                      </li>
                    );
                  })}
                </ul>
              </div>

              <div className="rounded-2xl border border-amber-200 bg-amber-50/70 px-4 py-3 text-sm text-cx-muted" data-testid="cadm01-profile-readonly-reason">
                <div className="flex items-start gap-3">
                  <Info className="mt-0.5 h-4 w-4 text-cx-warn" />
                  <p>{String(profile.editableReason || 'Read only')}</p>
                </div>
              </div>
            </CardContent>
          </Card>
        </section>
      )}

      {config && screenState !== 'loading' && screenState !== 'failure' && (
        <section
          id="cadm01-effective-config"
          className={`${collegeDeskSectionClass} mb-4 p-4`}
          data-testid="cadm01-effective-config"
        >
          <div className="mb-4 flex flex-col gap-2 lg:flex-row lg:items-end lg:justify-between">
            <div>
              <h2 className="text-lg font-medium text-cx-ink">Effective configuration</h2>
              <p className="text-sm text-cx-muted">
                Source, scope, version, and current setting state stay visible even while save flows remain disabled.
              </p>
            </div>
            <Badge status={screenState === 'no-delegation' ? 'PENDING' : 'OPEN'} className="w-fit gap-1 normal-case tracking-normal">
              <Settings2 className="h-3.5 w-3.5" />
              {screenState === 'no-delegation' ? 'No delegated settings available' : 'Read path available'}
            </Badge>
          </div>
          {screenState === 'no-delegation' && (
            <p className="mb-3 rounded-2xl border border-amber-200 bg-amber-50/70 px-4 py-3 text-sm text-cx-muted" data-testid="cadm01-no-delegation">
              No delegated settings available — first catalogue has profile fields only (US-020 deferred). Settings stay
              Inherited, Locked, or Unavailable from IADM-02.
            </p>
          )}
          {screenState === 'empty' && (
            <p data-testid="cadm01-config-empty" className="rounded-2xl border border-cx-line/70 bg-cx-canvas px-4 py-3 text-sm text-cx-muted">
              No configuration items returned.
            </p>
          )}
          <div className="overflow-x-auto">
            <table className="min-w-full text-left text-sm">
              <thead className="border-b border-cx-line/80 text-cx-muted">
                <tr>
                  <th className="px-3 py-2 text-[11px] uppercase tracking-[0.16em]">Key</th>
                  <th className="px-3 py-2 text-[11px] uppercase tracking-[0.16em]">Value</th>
                  <th className="px-3 py-2 text-[11px] uppercase tracking-[0.16em]">Source</th>
                  <th className="px-3 py-2 text-[11px] uppercase tracking-[0.16em]">Scope</th>
                  <th className="px-3 py-2 text-[11px] uppercase tracking-[0.16em]">Version</th>
                  <th className="px-3 py-2 text-[11px] uppercase tracking-[0.16em]">State</th>
                </tr>
              </thead>
              <tbody>
                {items.map((item) => {
                  const tone = stateTone(String(item.state || ''));
                  const Icon = tone.icon;
                  return (
                    <tr
                      key={String(item.key)}
                      className="cursor-pointer border-b border-cx-line/70 transition hover:bg-cx-canvas/80 last:border-0"
                      data-testid={`cadm01-setting-${String(item.key)}`}
                      onClick={() => setSelectedSetting(item)}
                    >
                      <td className="px-3 py-3 font-medium text-cx-ink">{String(item.key)}</td>
                      <td className="px-3 py-3 text-cx-ink">{String(item.effectiveValue ?? '—')}</td>
                      <td className="px-3 py-3 text-cx-muted">{String(item.source || '—')}</td>
                      <td className="px-3 py-3 text-cx-muted">{String(item.scope || '—')}</td>
                      <td className="px-3 py-3 font-mono text-xs text-cx-muted">{String(item.version ?? 'not supplied')}</td>
                      <td className="px-3 py-3">
                        <Badge status={tone.status} className="gap-1 normal-case tracking-normal">
                          <Icon className="h-3.5 w-3.5" />
                          <span aria-hidden="true">{stateIcon(String(item.state || ''))}</span>
                          {tone.label}
                        </Badge>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
          {selectedSetting && (
            <aside className="mt-4 rounded-2xl border border-cx-line/70 bg-cx-canvas/80 p-4 text-sm shadow-sm" data-testid="cadm01-setting-detail">
              <div className="flex flex-wrap items-center gap-2">
                <h3 className="font-medium text-cx-ink">{String(selectedSetting.key)}</h3>
                <Badge status="LOCKED" className="gap-1 normal-case tracking-normal">
                  <Lock className="h-3.5 w-3.5" />
                  No edit or override control
                </Badge>
              </div>
              <p className="mt-3 text-cx-ink">{String(selectedSetting.reason || 'Local editing is unavailable.')}</p>
              <p className="mt-2 text-cx-muted">
                Contact your institute administrator — owning IADM process route not yet published for this
                item.
              </p>
              <p className="mt-2 text-cx-muted">No edit or override control is available.</p>
            </aside>
          )}
        </section>
      )}

      {Boolean(overview?.canViewHistory) && history && (
        <section id="cadm01-history" className={`${collegeDeskSectionClass} p-4`} data-testid="cadm01-history">
          <div className="mb-3 flex flex-col gap-2 lg:flex-row lg:items-end lg:justify-between">
            <div>
              <h2 className="text-lg font-medium text-cx-ink">Change history</h2>
              <p className="text-sm text-cx-muted">
                Shared audit path. Before/after values stay hidden by default (US-026).
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <label className="flex items-center gap-2 rounded-lg border border-cx-line bg-white px-3 py-1.5 text-xs text-cx-muted">
                <input
                  type="checkbox"
                  checked={revealHistoryValues}
                  onChange={(e) => setRevealHistoryValues(e.target.checked)}
                  data-testid="cadm01-history-reveal"
                />
                Reveal before/after values
              </label>
              <Badge status="OPEN" className="w-fit gap-1 normal-case tracking-normal">
                <FileClock className="h-3.5 w-3.5" />
                {String(history.source || '')}
              </Badge>
            </div>
          </div>
          {historyItems.length === 0 ? (
            <p data-testid="cadm01-history-empty" className="rounded-2xl border border-cx-line/70 bg-cx-canvas px-4 py-3 text-sm text-cx-muted">
              No CADM-01 audit events yet.
            </p>
          ) : (
            <ul className="space-y-2 text-sm">
              {historyItems.map((h, idx) => (
                <li
                  key={String(h.auditReference || idx)}
                  data-testid={`cadm01-history-row-${idx}`}
                  className="rounded-2xl border border-cx-line/70 bg-cx-surface/90 px-4 py-3 shadow-sm"
                >
                  <div className="flex flex-col gap-2 lg:flex-row lg:items-center lg:justify-between">
                    <div className="space-y-1">
                      <p className="font-medium text-cx-ink">{String(h.item || '—')}</p>
                      <p className="text-xs text-cx-muted">{String(h.time || '—')}</p>
                      <p className="text-xs text-cx-muted" data-testid={`cadm01-history-values-${idx}`}>
                        Before: {String(h.beforeValue ?? 'hidden')} → After: {String(h.afterValue ?? 'hidden')}
                      </p>
                    </div>
                    <div className="flex flex-wrap items-center gap-2">
                      <Badge status={String(h.outcome || '').toUpperCase() === 'SUCCESS' ? 'APPROVED' : 'REJECTED'} className="normal-case tracking-normal">
                        {String(h.outcome || '—')}
                      </Badge>
                      <span className="rounded-full bg-cx-canvas px-3 py-1 font-mono text-[11px] text-cx-muted">
                        ref {String(h.auditReference || '—')}
                      </span>
                    </div>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>
      )}
    </CollegeDeskShell>
  );
}
