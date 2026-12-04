'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { ArrowLeft, ShieldAlert, Lock } from 'lucide-react';
import { ResourcesShell } from '../../resources-shell';

type CampusDetail = {
  id: string;
  collegeId: string;
  code: string;
  name: string;
  isPrimary?: boolean;
  status: string;
  operationalAvailability?: string;
  freshness?: string;
  readOnly?: boolean;
  message?: string;
};

export default function CampusDetailPage() {
  const params = useParams<{ id: string }>();
  const id = params?.id || '';
  const [data, setData] = useState<CampusDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!id) return;
    void (async () => {
      setLoading(true);
      try {
        const res = await fetch(`/api/college/resources?view=campus-detail&id=${encodeURIComponent(id)}`, {
          cache: 'no-store',
        });
        const body = (await res.json().catch(() => ({}))) as CampusDetail;
        if (!res.ok) {
          setError(body.message || 'Unable to load campus detail.');
        } else {
          setData(body);
        }
      } catch {
        setError('Campus Resources service is unavailable.');
      } finally {
        setLoading(false);
      }
    })();
  }, [id]);

  return (
    <ResourcesShell
      title={data ? `${data.name} (${data.code})` : 'Campus Detail'}
      subtitle="Read-only source-backed campus record from IADM-01."
    >
      <div className="mb-4">
        <Link
          href="/college/resources"
          data-testid="cadm05-back-to-resources"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-[#1F6FEB] hover:underline"
        >
          <ArrowLeft className="w-4 h-4" />
          Back to Campus Resources
        </Link>
      </div>

      {loading && (
        <div className="bg-white border border-[#CBD5E1] rounded p-6 text-sm text-[#475569]">
          Loading campus detail...
        </div>
      )}

      {!loading && error && (
        <div
          data-testid="cadm05-detail-error"
          className="bg-[#FEF2F2] border border-[#FECACA] text-[#991B1B] rounded p-4 text-sm flex items-center gap-2"
        >
          <ShieldAlert className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {!loading && !error && data && (
        <div className="space-y-6" data-testid="cadm05-campus-detail-card">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
            <div className="bg-white border border-[#CBD5E1] rounded p-5 space-y-3">
              <h2 className="text-sm font-semibold uppercase tracking-wide text-[#475569]">
                Campus Identity
              </h2>
              <dl className="space-y-2 text-sm">
                <div className="flex justify-between gap-4">
                  <dt className="text-[#64748B]">Code</dt>
                  <dd className="font-mono font-medium text-[#0F172A]">{data.code}</dd>
                </div>
                <div className="flex justify-between gap-4">
                  <dt className="text-[#64748B]">Name</dt>
                  <dd className="font-medium text-[#0F172A]">{data.name}</dd>
                </div>
                <div className="flex justify-between gap-4">
                  <dt className="text-[#64748B]">Primary Campus</dt>
                  <dd className="font-medium text-[#0F172A]">{data.isPrimary ? 'Yes' : 'No'}</dd>
                </div>
                <div className="flex justify-between gap-4">
                  <dt className="text-[#64748B]">Campus ID</dt>
                  <dd className="font-mono text-xs text-[#475569]">{data.id}</dd>
                </div>
                <div className="flex justify-between gap-4">
                  <dt className="text-[#64748B]">College ID</dt>
                  <dd className="font-mono text-xs text-[#475569]">{data.collegeId}</dd>
                </div>
              </dl>
            </div>

            <div className="bg-white border border-[#CBD5E1] rounded p-5 space-y-3">
              <h2 className="text-sm font-semibold uppercase tracking-wide text-[#475569]">
                Source Status &amp; Availability
              </h2>
              <dl className="space-y-2 text-sm">
                <div className="flex justify-between gap-4">
                  <dt className="text-[#64748B]">Source Status (Verbatim)</dt>
                  <dd>
                    <span className="px-2 py-0.5 rounded text-xs font-medium bg-[#DCFCE7] text-[#166534]">
                      {data.status}
                    </span>
                  </dd>
                </div>
                <div className="flex justify-between gap-4">
                  <dt className="text-[#64748B]">Operational Availability</dt>
                  <dd className="text-[#475569]">{data.operationalAvailability || 'unknown'}</dd>
                </div>
                <div className="flex justify-between gap-4">
                  <dt className="text-[#64748B]">Source Freshness</dt>
                  <dd className="font-mono text-xs text-[#475569]">{data.freshness || 'not supplied'}</dd>
                </div>
                <div className="flex justify-between gap-4">
                  <dt className="text-[#64748B]">Owning Service</dt>
                  <dd className="text-[#0F172A]">IADM-01 (Institute &amp; Tenant Lifecycle)</dd>
                </div>
              </dl>
            </div>
          </div>

          <div className="bg-[#F8FAFC] border border-[#CBD5E1] rounded p-4 text-xs text-[#475569] flex items-center gap-2">
            <Lock className="w-4 h-4 text-[#1F6FEB] shrink-0" />
            <span>
              Read-only campus record. No edit, delete, timetable occupancy, or export controls exist in CADM-05 V1.
            </span>
          </div>
        </div>
      )}
    </ResourcesShell>
  );
}
