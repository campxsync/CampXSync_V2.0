'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';

const TABS = [
  { label: 'Requisitions & Postings', href: '/college/recruitment/requisitions', testId: 'hrm06-tab-requisitions' },
  { label: 'ATS Pipeline', href: '/college/recruitment/pipeline', testId: 'hrm06-tab-pipeline' },
  { label: 'Interviews & Scorecards', href: '/college/recruitment/interviews', testId: 'hrm06-tab-interviews' },
  { label: 'Offers & SoD Approval', href: '/college/recruitment/offers', testId: 'hrm06-tab-offers' },
  { label: 'Onboarding & Readiness', href: '/college/recruitment/onboarding', testId: 'hrm06-tab-onboarding' },
];

export function RecruitmentNav({ readOnlyR04 = false }: { readOnlyR04?: boolean }) {
  const pathname = usePathname();
  const visibleTabs = readOnlyR04 ? TABS.filter((t) => t.href.endsWith('/onboarding')) : TABS;

  return (
    <div className="border-b border-slate-200 bg-white px-6 pt-5">
      <div className="flex flex-wrap items-center justify-between gap-4 pb-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wider text-indigo-600">
            HRM-06 · Recruitment &amp; Onboarding
          </p>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            {readOnlyR04 ? 'Campus Onboarding Readiness (R2 Read-Only)' : 'Talent Acquisition & Day-1 Onboarding'}
          </h1>
        </div>
        <span
          data-testid="hrm06-service-badge"
          className="inline-flex items-center rounded-full bg-emerald-50 px-3 py-1 text-xs font-medium text-emerald-700 ring-1 ring-emerald-200"
        >
          Gateway :8080 → HRM-06 :8120 · 100% FORCE RLS
        </span>
      </div>
      <nav className="-mb-px flex gap-6 overflow-x-auto" aria-label="HRM-06 sections">
        {visibleTabs.map((tab) => {
          const active = pathname === tab.href;
          return (
            <Link
              key={tab.href}
              href={tab.href}
              data-testid={tab.testId}
              className={`whitespace-nowrap border-b-2 pb-3 text-sm font-medium transition-colors ${
                active
                  ? 'border-indigo-600 text-indigo-600'
                  : 'border-transparent text-slate-500 hover:border-slate-300 hover:text-slate-700'
              }`}
            >
              {tab.label}
            </Link>
          );
        })}
      </nav>
    </div>
  );
}
