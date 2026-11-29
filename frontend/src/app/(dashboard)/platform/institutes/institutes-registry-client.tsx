'use client';

import React, { useState, useMemo } from 'react';
import Link from 'next/link';
import { Building2, Plus, Search, Calendar, ShieldCheck, Users, Filter, CheckCircle2, AlertCircle, ExternalLink } from 'lucide-react';
import { Card, CardHeader, CardTitle, CardDescription, CardContent } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import { formatDate, cn } from '@/lib/utils';
import { DeskPageHeader, deskGlassPanelClass } from '@/components/ui/desk-page-header';

export interface InstituteRecord {
  id: string;
  name: string;
  code: string;
  status: string;
  created_at: string;
  updated_at: string;
  college_count: number;
  user_count: number;
}

interface InstitutesRegistryClientProps {
  initialInstitutes: InstituteRecord[];
  /** When set, list call failed — show unavailable (never silent zero). */
  loadError?: string | null;
}

type LifecycleFilter = 'ALL' | 'ACTIVE' | 'ONBOARDING' | 'SUSPENDED' | 'ARCHIVED';

export function InstitutesRegistryClient({
  initialInstitutes,
  loadError = null,
}: InstitutesRegistryClientProps) {
  const [searchQuery, setSearchQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState<LifecycleFilter>('ALL');

  // IADM-01 states: ONBOARDING, ACTIVE, SUSPENDED, ARCHIVED (no OFFBOARDED)
  const normalizeStatus = (status: string): Exclude<LifecycleFilter, 'ALL'> => {
    const s = (status || '').toUpperCase();
    if (s === 'ACTIVE') return 'ACTIVE';
    if (s === 'SUSPENDED') return 'SUSPENDED';
    if (s === 'ARCHIVED' || s === 'OFFBOARDED') return 'ARCHIVED';
    if (s === 'INACTIVE' || s === 'ONBOARDING' || s === 'REQUESTED' || s === 'PROVISIONING') return 'ONBOARDING';
    return 'ONBOARDING';
  };

  const statusCounts = useMemo(() => {
    const counts = { ALL: initialInstitutes.length, ACTIVE: 0, ONBOARDING: 0, SUSPENDED: 0, ARCHIVED: 0 };
    initialInstitutes.forEach((inst) => {
      const norm = normalizeStatus(inst.status);
      counts[norm]++;
    });
    return counts;
  }, [initialInstitutes]);

  const filteredInstitutes = useMemo(() => {
    return initialInstitutes.filter((inst) => {
      const norm = normalizeStatus(inst.status);
      if (statusFilter !== 'ALL' && norm !== statusFilter) {
        return false;
      }
      if (searchQuery.trim()) {
        const q = searchQuery.toLowerCase();
        const nameMatch = (inst.name || '').toLowerCase().includes(q);
        const codeMatch = (inst.code || '').toLowerCase().includes(q);
        const idMatch = inst.id.toLowerCase().includes(q);
        return nameMatch || codeMatch || idMatch;
      }
      return true;
    });
  }, [initialInstitutes, statusFilter, searchQuery]);

  return (
    <div className="mx-auto max-w-6xl space-y-6 p-6" data-testid="iadm01-institutes-registry">
      <DeskPageHeader
        eyebrow="IADM-01 — Institutes Registry"
        title="Institutes & Tenancies Registry"
        badge="IADM-01 Specimen"
        description="Authoritative registry of all provisioned institutions, university campuses, and multi-tenant nodes."
        actions={
          <Link href="/platform/institutes/new">
            <Button variant="primary" size="sm">
              <Plus className="mr-1.5 h-4 w-4" />
              Onboard New Institute
            </Button>
          </Link>
        }
      />

      <Card className={cn(deskGlassPanelClass, 'border-0 shadow-sm')}>
        <CardContent className="pt-5 pb-4 space-y-4">
          <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
            {/* Status Filter Buttons */}
            <div className="flex flex-wrap items-center gap-1.5 p-1 bg-cx-canvas rounded-[8px] border border-cx-line">
              {(['ALL', 'ACTIVE', 'ONBOARDING', 'SUSPENDED', 'ARCHIVED'] as const).map((tab) => (
                <button
                  key={tab}
                  type="button"
                  onClick={() => setStatusFilter(tab)}
                  className={`px-3 py-1.5 text-xs font-semibold rounded-[6px] transition-all capitalize ${
                    statusFilter === tab
                      ? 'bg-cx-surface text-cx-ink shadow-xs border border-cx-line'
                      : 'text-cx-muted hover:text-cx-ink'
                  }`}
                  data-testid={`iadm01-filter-${tab.toLowerCase()}`}
                >
                  {tab.toLowerCase()} ({statusCounts[tab]})
                </button>
              ))}
            </div>

            {/* Search Input */}
            <div className="relative w-full sm:w-72">
              <Search className="absolute left-3 top-2.5 h-4 w-4 text-cx-muted" />
              <Input
                type="text"
                placeholder="Search by name, code, or UUID..."
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                className="pl-9 text-xs"
              />
            </div>
          </div>
        </CardContent>
      </Card>

      <Card className={cn(deskGlassPanelClass, 'border-0 shadow-sm')}>
        <CardHeader className="py-4 border-b border-cx-line">
          <div className="flex items-center justify-between">
            <div>
              <CardTitle className="text-sm font-semibold text-cx-ink">
                Registered Institutional Tenants ({filteredInstitutes.length})
              </CardTitle>
              <CardDescription className="text-xs">
                Authoritative records from IADM-01 (Institute & Tenant Lifecycle) via the API Gateway
              </CardDescription>
            </div>
          </div>
        </CardHeader>
        <CardContent className="pt-4" data-testid="iadm01-institutes-table">
          {loadError ? (
            <div
              className="rounded-[8px] border border-amber-200 bg-amber-50 px-4 py-6 text-center text-sm text-amber-900"
              data-testid="iadm01-institutes-unavailable"
              role="alert"
            >
              Institute list is unavailable. Retry shortly.
            </div>
          ) : filteredInstitutes.length === 0 ? (
            <div className="text-center py-10" data-testid="iadm01-institutes-empty">
              <Building2 className="mx-auto h-10 w-10 text-cx-muted/50" />
              <p className="mt-2 text-sm font-semibold text-cx-ink">No Institutes Matching Criteria</p>
              <p className="text-xs text-cx-muted mt-1">
                {searchQuery ? 'Try adjusting your search query or status filter.' : 'Begin by onboarding your first institutional tenant.'}
              </p>
              {searchQuery ? (
                <Button variant="outline" size="sm" onClick={() => { setSearchQuery(''); setStatusFilter('ALL'); }} className="mt-4">
                  Clear Filters
                </Button>
              ) : (
                <Link href="/platform/institutes/new" className="inline-block mt-4">
                  <Button variant="primary" size="sm">
                    Launch Onboarding Wizard
                  </Button>
                </Link>
              )}
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead>
                  <tr className="border-b border-cx-line text-cx-muted">
                    <th className="pb-3 font-semibold uppercase tracking-wider">Institute Name</th>
                    <th className="pb-3 font-semibold uppercase tracking-wider">Tenant Code</th>
                    <th className="pb-3 font-semibold uppercase tracking-wider">Status Badge</th>
                    <th className="pb-3 font-semibold uppercase tracking-wider text-right">Colleges</th>
                    <th className="pb-3 font-semibold uppercase tracking-wider">Created Date</th>
                    <th className="pb-3 font-semibold uppercase tracking-wider">Open</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-cx-line">
                  {filteredInstitutes.map((inst) => {
                    const norm = normalizeStatus(inst.status);
                    return (
                      <tr key={inst.id} className="hover:bg-cx-canvas" data-testid={`iadm01-institute-row-${inst.code}`}>
                        <td className="py-3.5 font-medium text-cx-ink">
                          <div className="flex items-center gap-2.5">
                            <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-[6px] bg-[#E8F0FE] text-cx-primary">
                              <Building2 className="h-4 w-4" />
                            </div>
                            <div>
                              <span className="font-semibold block text-sm">{inst.name || 'Unnamed Tenant'}</span>
                              <span className="text-[11px] text-cx-muted font-mono">{inst.id}</span>
                            </div>
                          </div>
                        </td>
                        <td className="py-3.5 font-mono font-semibold text-cx-ink">{inst.code}</td>
                        <td className="py-3.5">
                          <Badge status={norm} />
                        </td>
                        <td className="py-3.5 text-right font-medium text-cx-ink">
                          {inst.college_count ?? 0}
                        </td>
                        <td className="py-3.5 text-cx-muted font-mono">{formatDate(inst.created_at)}</td>
                        <td className="py-3.5">
                          <Link
                            href={`/platform/institutes/${inst.id}`}
                            className="inline-flex items-center text-cx-primary hover:underline"
                            data-testid={`iadm01-open-institute-${inst.code}`}
                          >
                            Open <ExternalLink className="ml-1 h-3 w-3" />
                          </Link>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
