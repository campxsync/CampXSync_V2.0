'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useParams } from 'next/navigation';
import { ArrowLeft, Lock, ShieldAlert } from 'lucide-react';
import { DirectoryShell } from '../../directory-shell';

type StudentDetail = {
  id?: string;
  enrollmentNo?: string;
  admissionNo?: string;
  displayName?: string;
  firstName?: string;
  lastName?: string;
  status?: string;
  collegeId?: string;
  programName?: string;
  batchName?: string;
  institutionalEmail?: string;
  institutionalPhone?: string;
  personAccountLinkRef?: string;
  linkStatus?: string;
  sourceLabel?: string;
  lastRefreshedAt?: string;
  message?: string;
  errorCode?: string;
};

export default function StudentDirectoryDetailPage() {
  const params = useParams<{ id: string }>();
  const studentId = params?.id || '';
  const [detail, setDetail] = useState<StudentDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!studentId) return;
    void (async () => {
      setLoading(true);
      setError(null);
      try {
        const res = await fetch(
          `/api/college/directory?view=student-detail&id=${encodeURIComponent(studentId)}`,
          { cache: 'no-store' }
        );
        const body = (await res.json().catch(() => ({}))) as StudentDetail;
        if (!res.ok) {
          setError(body.message || 'Unable to load student detail.');
        } else {
          setDetail(body);
        }
      } catch {
        setError('Directory service is unavailable.');
      } finally {
        setLoading(false);
      }
    })();
  }, [studentId]);

  return (
    <DirectoryShell
      title={detail?.displayName || 'Student Directory Detail'}
      subtitle="Read-only T1/T2 directory view. Authoritative master edits stay in Student Module."
    >
      <div className="space-y-5">
        <Link
          href="/college/directory/students"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-[#1F6FEB] hover:underline"
        >
          <ArrowLeft className="w-4 h-4" /> Back to Student Directory
        </Link>

        {loading && (
          <div className="bg-white border border-[#CBD5E1] rounded p-6 text-sm text-[#475569]">
            Loading student record...
          </div>
        )}

        {!loading && error && (
          <div
            data-testid="cadm04-student-detail-error"
            className="bg-[#FEF2F2] border border-[#FECACA] text-[#991B1B] rounded p-4 text-sm flex items-center gap-2"
          >
            <ShieldAlert className="w-4 h-4 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {!loading && detail && (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <div className="lg:col-span-2 space-y-4">
              <div
                data-testid="cadm04-t3-t4-suppressed-banner"
                className="bg-[#EFF6FF] border border-[#BFDBFE] text-[#1E3A8A] rounded p-3.5 text-xs flex items-center gap-2"
              >
                <Lock className="w-4 h-4 shrink-0" />
                <span>
                  T3 Restricted Personal (DOB, home address, personal phone/email, guardian details) and T4
                  Government IDs are suppressed in CADM-04 V1.
                </span>
              </div>

              <div className="bg-white border border-[#CBD5E1] rounded p-5 space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[#E2E8F0] pb-3">
                  <div>
                    <h2 className="text-base font-semibold text-[#0F172A]">
                      {detail.displayName || `${detail.firstName || ''} ${detail.lastName || ''}`.trim()}
                    </h2>
                    <p className="text-xs text-[#475569]">
                      Enrollment No: {detail.enrollmentNo || '—'} · Source: {detail.sourceLabel || 'Student Module'}
                    </p>
                  </div>
                  <span className="px-2.5 py-0.5 rounded-full text-xs font-medium bg-[#DCFCE7] text-[#166534]">
                    {detail.status || 'ACTIVE'}
                  </span>
                </div>

                <dl className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-sm">
                  <div>
                    <dt className="text-xs text-[#64748B]">First Name</dt>
                    <dd className="font-medium text-[#0F172A] mt-0.5">{detail.firstName || '—'}</dd>
                  </div>
                  <div>
                    <dt className="text-xs text-[#64748B]">Last Name</dt>
                    <dd className="font-medium text-[#0F172A] mt-0.5">{detail.lastName || '—'}</dd>
                  </div>
                  <div>
                    <dt className="text-xs text-[#64748B]">Institutional Email</dt>
                    <dd className="font-medium text-[#0F172A] mt-0.5">{detail.institutionalEmail || '—'}</dd>
                  </div>
                  <div>
                    <dt className="text-xs text-[#64748B]">Admission No</dt>
                    <dd className="font-medium text-[#0F172A] mt-0.5">{detail.admissionNo || '—'}</dd>
                  </div>
                  <div>
                    <dt className="text-xs text-[#64748B]">Last Refreshed</dt>
                    <dd className="text-xs text-[#475569] mt-0.5">
                      {detail.lastRefreshedAt ? new Date(detail.lastRefreshedAt).toLocaleString() : '—'}
                    </dd>
                  </div>
                </dl>
              </div>
            </div>

            <div className="bg-white border border-[#CBD5E1] rounded p-5 space-y-4 h-fit">
              <h3 className="text-sm font-semibold text-[#0F172A]">Account Link &amp; Actions</h3>
              <div className="text-xs text-[#475569] space-y-1">
                <p>
                  Link Status: <strong className="text-[#0F172A]">{detail.linkStatus || 'UNLINKED'}</strong>
                </p>
                {detail.personAccountLinkRef && (
                  <p className="font-mono break-all">Ref: {detail.personAccountLinkRef}</p>
                )}
              </div>
              <div className="space-y-2 pt-2">
                <Link
                  href={`/college/directory/corrections?ref=${encodeURIComponent(detail.id || '')}`}
                  className="block w-full text-center px-3 py-2 bg-[#1F6FEB] text-white text-xs font-medium rounded"
                >
                  Raise Correction Referral
                </Link>
                <Link
                  href={`/college/directory/quality?ref=${encodeURIComponent(detail.id || '')}`}
                  className="block w-full text-center px-3 py-2 bg-white border border-[#CBD5E1] text-[#0F172A] text-xs font-medium rounded"
                >
                  Flag Quality Finding
                </Link>
                <Link
                  href={`/college/directory/account-links?ref=${encodeURIComponent(detail.id || '')}`}
                  className="block w-full text-center px-3 py-2 bg-white border border-[#CBD5E1] text-[#0F172A] text-xs font-medium rounded"
                >
                  Request Account Link
                </Link>
                <Link
                  href={`/college/directory/history?subjectRefId=${encodeURIComponent(detail.id || '')}`}
                  className="block w-full text-center px-3 py-2 bg-white border border-[#CBD5E1] text-[#1F6FEB] text-xs font-medium rounded"
                >
                  View Person History
                </Link>
              </div>
            </div>
          </div>
        )}
      </div>
    </DirectoryShell>
  );
}
