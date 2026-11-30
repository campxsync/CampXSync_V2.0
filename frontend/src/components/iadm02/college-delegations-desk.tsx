'use client';

import { useCallback, useEffect, useState } from 'react';
import { Button } from '@/components/ui/button';
import { DeskPageHeader, deskGlassPanelClass } from '@/components/ui/desk-page-header';
import { cn } from '@/lib/utils';

type CatalogueItem = {
  itemKey: string;
  label?: string;
  kind?: string;
  validationRule?: string;
};

type DelegationRow = {
  delegationId: string;
  collegeId?: string;
  collegeCode?: string;
  collegeName?: string;
  itemKey?: string;
  status?: string;
  grantedBy?: string;
  validUntil?: string;
  expiringSoon?: boolean;
  reason?: string;
};

type CollegeOption = { id: string; code?: string; name?: string };

type Props = {
  /** BFF base for list/grant — platform or institution. */
  apiBase: string;
  /** Optional colleges list endpoint (R03 / R01). */
  collegesApi?: string;
  title: string;
  eyebrow: string;
  description: string;
  canMutate: boolean;
  testIdPrefix: string;
};

/**
 * Shared IADM-02 college-setting delegation desk (list / grant / revoke / renew).
 */
export function CollegeDelegationsDesk({
  apiBase,
  collegesApi,
  title,
  eyebrow,
  description,
  canMutate,
  testIdPrefix,
}: Props) {
  const [items, setItems] = useState<DelegationRow[]>([]);
  const [catalogue, setCatalogue] = useState<CatalogueItem[]>([]);
  const [colleges, setColleges] = useState<CollegeOption[]>([]);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [msg, setMsg] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const [collegeId, setCollegeId] = useState('');
  const [itemKey, setItemKey] = useState('website');
  const [grantReason, setGrantReason] = useState('DEMO college-setting delegation grant');
  const [revokeReason, setRevokeReason] = useState('');
  const [revokeTarget, setRevokeTarget] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const qs = statusFilter !== 'ALL' ? `?status=${encodeURIComponent(statusFilter)}` : '';
      const [listRes, catRes] = await Promise.all([
        fetch(`${apiBase}${qs}`),
        fetch(apiBase.includes('/institution/')
          ? '/api/institution/configuration/delegable-catalogue'
          : '/api/platform/configuration/delegable-catalogue'),
      ]);
      const listBody = await listRes.json();
      const catBody = await catRes.json();
      if (!listRes.ok) {
        throw new Error(listBody.detail || listBody.errorCode || 'Delegations unavailable');
      }
      setItems(Array.isArray(listBody.items) ? listBody.items : []);
      setCatalogue(Array.isArray(catBody.items) ? catBody.items : []);
      if (catalogue.length === 0 && Array.isArray(catBody.items) && catBody.items[0]?.itemKey) {
        setItemKey(catBody.items[0].itemKey);
      }

      if (collegesApi) {
        const cRes = await fetch(collegesApi);
        const cBody = await cRes.json();
        if (cRes.ok) {
          const rows = Array.isArray(cBody.items)
            ? cBody.items
            : Array.isArray(cBody.colleges)
              ? cBody.colleges
              : [];
          setColleges(
            rows.map((r: { id?: string; collegeId?: string; code?: string; name?: string }) => ({
              id: String(r.id || r.collegeId || ''),
              code: r.code,
              name: r.name,
            })).filter((c: CollegeOption) => c.id)
          );
        }
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to load');
      setItems([]);
    } finally {
      setLoading(false);
    }
  }, [apiBase, collegesApi, statusFilter, catalogue.length]);

  useEffect(() => {
    void load();
  }, [load]);

  async function grant() {
    setBusy(true);
    setMsg(null);
    try {
      const res = await fetch(apiBase, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ collegeId, itemKey, reason: grantReason }),
      });
      const body = await res.json();
      if (!res.ok) {
        throw new Error(body.detail || body.errorCode || 'Grant refused');
      }
      setMsg(`Granted until ${body.validUntil || '—'}`);
      await load();
    } catch (e) {
      setMsg(e instanceof Error ? e.message : 'Grant failed');
    } finally {
      setBusy(false);
    }
  }

  async function revoke(id: string) {
    if (!revokeReason.trim()) {
      setMsg('A revoke reason is required.');
      return;
    }
    setBusy(true);
    setMsg(null);
    try {
      const res = await fetch(`${apiBase}/${encodeURIComponent(id)}/revoke`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ reason: revokeReason }),
      });
      const body = await res.json();
      if (!res.ok) {
        throw new Error(body.detail || body.errorCode || 'Revoke refused');
      }
      setMsg('Delegation revoked — next lookup returns revoked.');
      setRevokeTarget(null);
      setRevokeReason('');
      await load();
    } catch (e) {
      setMsg(e instanceof Error ? e.message : 'Revoke failed');
    } finally {
      setBusy(false);
    }
  }

  async function renew(id: string) {
    setBusy(true);
    setMsg(null);
    try {
      const res = await fetch(`${apiBase}/${encodeURIComponent(id)}/renew`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ reason: 'Renew college-setting delegation for another 90 days' }),
      });
      const body = await res.json();
      if (!res.ok) {
        throw new Error(body.detail || body.errorCode || 'Renew refused');
      }
      setMsg(`Renewed until ${body.validUntil || '—'}`);
      await load();
    } catch (e) {
      setMsg(e instanceof Error ? e.message : 'Renew failed');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="mx-auto max-w-6xl space-y-8 p-6" data-testid={`${testIdPrefix}-desk`}>
      <DeskPageHeader eyebrow={eyebrow} title={title} description={description} />

      {error && (
        <div
          className={cn(deskGlassPanelClass, 'border-red-300/40 p-4 text-sm text-red-700')}
          data-testid={`${testIdPrefix}-error`}
        >
          {error}
        </div>
      )}
      {msg && (
        <div className={cn(deskGlassPanelClass, 'p-3 text-sm')} data-testid={`${testIdPrefix}-msg`}>
          {msg}
        </div>
      )}

      {canMutate && !error && (
        <section className={cn(deskGlassPanelClass, 'space-y-3 p-4')} data-testid={`${testIdPrefix}-grant`}>
          <h2 className="text-sm font-semibold text-cx-ink">Grant delegation</h2>
          <p className="text-xs text-cx-muted">
            One college and one catalogue item. Validity is a fixed 90 days from grant.
          </p>
          <div className="flex flex-wrap gap-3">
            <label className="flex min-w-[14rem] flex-1 flex-col gap-1 text-sm">
              <span className="text-cx-muted">College</span>
              {colleges.length > 0 ? (
                <select
                  data-testid={`${testIdPrefix}-college`}
                  className="rounded-lg border border-cx-line bg-cx-canvas/50 px-3 py-2"
                  value={collegeId}
                  onChange={(e) => setCollegeId(e.target.value)}
                >
                  <option value="">Select college</option>
                  {colleges.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.name || c.code || c.id}
                    </option>
                  ))}
                </select>
              ) : (
                <input
                  data-testid={`${testIdPrefix}-college`}
                  className="rounded-lg border border-cx-line bg-cx-canvas/50 px-3 py-2 font-mono text-xs"
                  value={collegeId}
                  onChange={(e) => setCollegeId(e.target.value)}
                  placeholder="College UUID"
                />
              )}
            </label>
            <label className="flex min-w-[10rem] flex-col gap-1 text-sm">
              <span className="text-cx-muted">Catalogue item</span>
              <select
                data-testid={`${testIdPrefix}-item`}
                className="rounded-lg border border-cx-line bg-cx-canvas/50 px-3 py-2"
                value={itemKey}
                onChange={(e) => setItemKey(e.target.value)}
              >
                {catalogue.map((c) => (
                  <option key={c.itemKey} value={c.itemKey}>
                    {c.label || c.itemKey}
                  </option>
                ))}
              </select>
            </label>
            <label className="flex min-w-[14rem] flex-1 flex-col gap-1 text-sm">
              <span className="text-cx-muted">Reason</span>
              <input
                data-testid={`${testIdPrefix}-grant-reason`}
                className="rounded-lg border border-cx-line bg-cx-canvas/50 px-3 py-2"
                value={grantReason}
                onChange={(e) => setGrantReason(e.target.value)}
              />
            </label>
          </div>
          <p className="text-xs text-cx-muted" data-testid={`${testIdPrefix}-validity-hint`}>
            Confirm: this grant lasts exactly 90 days from now.
          </p>
          <Button
            size="sm"
            disabled={busy || !collegeId || !itemKey}
            onClick={() => void grant()}
            data-testid={`${testIdPrefix}-grant-submit`}
          >
            Grant 90-day delegation
          </Button>
        </section>
      )}

      <section className={cn(deskGlassPanelClass, 'space-y-3 p-4')}>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="text-sm font-semibold text-cx-ink">Delegations</h2>
          <label className="flex items-center gap-2 text-sm">
            <span className="text-cx-muted">Status</span>
            <select
              data-testid={`${testIdPrefix}-status-filter`}
              className="rounded-lg border border-cx-line bg-cx-canvas/50 px-3 py-1.5"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
            >
              <option value="ALL">All</option>
              <option value="ACTIVE">Active</option>
              <option value="EXPIRED">Expired</option>
              <option value="REVOKED">Revoked</option>
            </select>
          </label>
        </div>

        {loading && (
          <p className="text-sm text-cx-muted" data-testid={`${testIdPrefix}-loading`}>
            Loading…
          </p>
        )}
        {!loading && items.length === 0 && (
          <p className="text-sm text-cx-muted" data-testid={`${testIdPrefix}-empty`}>
            No delegations match this filter.
          </p>
        )}

        <ul className="space-y-2" data-testid={`${testIdPrefix}-list`}>
          {items.map((row) => (
            <li
              key={row.delegationId}
              className="rounded-lg border border-cx-line/60 bg-cx-canvas/40 p-3"
              data-testid={`${testIdPrefix}-row`}
            >
              <div className="flex flex-wrap items-start justify-between gap-2">
                <div>
                  <p className="font-mono text-xs text-cx-muted">{row.itemKey}</p>
                  <p className="text-sm font-medium text-cx-ink">
                    {row.collegeName || row.collegeCode || row.collegeId}
                  </p>
                  <p className="mt-1 text-xs text-cx-muted">
                    Status{' '}
                    <span data-testid={`${testIdPrefix}-row-status`}>{row.status}</span>
                    {row.expiringSoon ? (
                      <span
                        className="ml-2 rounded bg-amber-100 px-1.5 py-0.5 text-amber-800"
                        data-testid={`${testIdPrefix}-expiring`}
                      >
                        Expiring soon
                      </span>
                    ) : null}
                  </p>
                  <p className="text-xs text-cx-muted">Valid until {row.validUntil || '—'}</p>
                </div>
                {canMutate && row.status === 'ACTIVE' && (
                  <div className="flex flex-wrap gap-2">
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={busy}
                      onClick={() => void renew(row.delegationId)}
                      data-testid={`${testIdPrefix}-renew`}
                    >
                      Renew
                    </Button>
                    <Button
                      size="sm"
                      variant="outline"
                      disabled={busy}
                      onClick={() => setRevokeTarget(row.delegationId)}
                      data-testid={`${testIdPrefix}-revoke-open`}
                    >
                      Revoke
                    </Button>
                  </div>
                )}
              </div>
              {revokeTarget === row.delegationId && (
                <div className="mt-3 flex flex-wrap items-end gap-2" data-testid={`${testIdPrefix}-revoke-form`}>
                  <label className="flex min-w-[16rem] flex-1 flex-col gap-1 text-sm">
                    <span className="text-cx-muted">Revoke reason (required)</span>
                    <input
                      data-testid={`${testIdPrefix}-revoke-reason`}
                      className="rounded-lg border border-cx-line bg-cx-canvas/50 px-3 py-2"
                      value={revokeReason}
                      onChange={(e) => setRevokeReason(e.target.value)}
                    />
                  </label>
                  <Button
                    size="sm"
                    disabled={busy}
                    onClick={() => void revoke(row.delegationId)}
                    data-testid={`${testIdPrefix}-revoke-submit`}
                  >
                    Confirm revoke
                  </Button>
                </div>
              )}
            </li>
          ))}
        </ul>
      </section>
    </div>
  );
}
