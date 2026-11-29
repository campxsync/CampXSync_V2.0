'use client';

import React, { useState, useEffect } from 'react';
import Link from 'next/link';
import {
  Clock,
  CalendarCheck2,
  CheckCircle2,
  AlertCircle,
  ArrowRight,
  BookOpen,
  Calendar,
  History,
  AlertTriangle,
  Play,
  Sliders,
  Presentation,
} from 'lucide-react';
import { DeskPageHeader } from '@/components/ui/desk-page-header';
import { Card, CardHeader, CardTitle, CardDescription, CardContent } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { PreferenceModal } from '@/components/preferences/preference-modal';
import { formatDate } from '@/lib/utils';
import { UserPreferences, PRODUCT_DEFAULTS, ROLE_DEFAULT_WIDGETS } from '@/lib/preferences/preference-model';

function formatTimeRange(startTime?: string, endTime?: string) {
  const start = (startTime || '').slice(0, 5) || '--:--';
  const end = (endTime || '').slice(0, 5) || '--:--';
  return `${start} - ${end}`;
}

function facultyInitials(displayName: string) {
  return displayName
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() ?? '')
    .join('');
}

export interface FacultyDashboardProps {
  displayName: string;
  userId: string;
  tenantId: string;
  todayDateStr: string;
  dayName: string;
  todaySlots: any[];
  allAssignedSlots: any[];
  upcomingSlots: any[];
  missedSessions: any[];
  openCount: number;
  submittedCount: number;
  initialPreferences?: UserPreferences;
}

export function FacultyDashboardView({
  displayName,
  userId,
  tenantId,
  todayDateStr,
  dayName,
  todaySlots,
  allAssignedSlots,
  upcomingSlots,
  missedSessions,
  openCount,
  submittedCount,
  initialPreferences,
}: FacultyDashboardProps) {
  const [preferences, setPreferences] = useState<UserPreferences>(
    initialPreferences || PRODUCT_DEFAULTS
  );
  const [isCustomizeOpen, setIsCustomizeOpen] = useState(false);

  useEffect(() => {
    const handlePrefChange = (e: any) => {
      if (e.detail) {
        setPreferences(e.detail);
      }
    };
    window.addEventListener('campx-preferences-changed', handlePrefChange);
    return () => {
      window.removeEventListener('campx-preferences-changed', handlePrefChange);
    };
  }, []);

  const roleConfig =
    preferences.roles?.faculty ||
    ROLE_DEFAULT_WIDGETS.faculty;

  const widgetOrder = roleConfig.order || ROLE_DEFAULT_WIDGETS.faculty.order;
  const hiddenWidgets = roleConfig.hidden || [];
  const isWidgetVisible = (id: string) => !hiddenWidgets.includes(id);

  const showToday = isWidgetVisible('today');
  const showUpcoming = isWidgetVisible('upcoming');
  const showMissed = isWidgetVisible('missed') && missedSessions.length > 0;

  const renderTodayPanel = () => {
    if (!showToday) return null;

    return (
      <div className="rounded-2xl border border-slate-200/80 bg-white/90 p-6 shadow-sm backdrop-blur-sm">
        <div className="flex items-center justify-between border-b border-slate-100 pb-4">
          <div className="flex items-center gap-3">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-cx-primary/10 text-cx-primary">
              <Presentation className="h-5 w-5" />
            </div>
            <div>
              <h2 className="text-sm font-bold text-cx-ink">
                Today&apos;s Scheduled Slots ({todaySlots.length})
              </h2>
              <p className="text-xs text-slate-500">
                Active instructional blocks and attendance verification controls
              </p>
            </div>
          </div>
          <span className="hidden rounded-full bg-blue-50 px-2.5 py-1 text-[10px] font-bold uppercase tracking-wider text-cx-primary sm:inline">
            {dayName}
          </span>
        </div>

        <div className="flex flex-col gap-4 pt-4">
          {todaySlots.length === 0 ? (
            <div className="flex flex-col items-center rounded-2xl border border-dashed border-slate-200 bg-slate-50/60 p-8 text-center">
              <BookOpen className="mb-3 h-10 w-10 text-slate-300" />
              <p className="text-sm font-semibold text-cx-ink">No Scheduled Classes Today</p>
              <p className="mt-1 max-w-sm text-xs text-slate-500">
                You have no teaching periods scheduled for {dayName}. Check upcoming slots or visit My Sessions.
              </p>
              <Link href="/faculty/sessions" className="mt-4">
                <Button variant="outline" size="sm" className="text-xs">
                  My Sessions <ArrowRight className="ml-1 h-3 w-3" />
                </Button>
              </Link>
            </div>
          ) : (
            todaySlots.map((slot) => {
              const isSubmitted = slot.attendanceState === 'SUBMITTED';
              const isOpen = slot.attendanceState === 'OPEN';

              return (
                <TodaySlotCard
                  key={slot.id}
                  slot={slot}
                  isSubmitted={isSubmitted}
                  isOpen={isOpen}
                />
              );
            })
          )}
        </div>
      </div>
    );
  };

  const renderUpcomingPanel = () => {
    if (!showUpcoming) return null;

    return (
      <div className="rounded-2xl border border-slate-200/80 bg-white/90 p-6 shadow-sm backdrop-blur-sm">
        <div className="flex items-center justify-between border-b border-slate-100 pb-4">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-xl bg-violet-100 text-violet-700">
              <Calendar className="h-4 w-4" />
            </div>
            <div>
              <h2 className="text-sm font-bold text-cx-ink">Upcoming Schedule & Weekly Outlook</h2>
              <p className="text-[11px] font-semibold text-violet-600">Tomorrow &amp; later</p>
            </div>
          </div>
          <Link
            href="/faculty/sessions"
            className="text-xs font-semibold text-cx-primary hover:underline"
          >
            My Sessions
          </Link>
        </div>

        <div className="space-y-3 pt-4">
          {upcomingSlots.length === 0 ? (
            <p className="py-4 text-center text-xs text-slate-500">
              No other upcoming slots recorded for this week.
            </p>
          ) : (
            upcomingSlots.slice(0, 5).map((slot) => (
              <div
                key={slot.id}
                className="flex flex-col gap-1.5 rounded-xl bg-slate-50/80 p-3.5 transition-colors hover:bg-slate-100/80"
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="text-xs font-bold text-cx-primary">
                    {slot.subject_code || slot.subjectCode} ({slot.subject_name || slot.subjectName})
                  </span>
                  <span className="font-mono text-[10px] text-slate-500">
                    {formatTimeRange(slot.start_time || slot.startTime, slot.end_time || slot.endTime)}
                  </span>
                </div>
                <p className="text-xs font-medium text-cx-ink">
                  Section: {slot.section_name || slot.sectionName || 'All Sections'}
                </p>
                <UpcomingSlotAction slotId={slot.id} />
              </div>
            ))
          )}
        </div>
      </div>
    );
  };

  const renderMissedPanel = () => {
    if (!showMissed) return null;

    return (
      <Card className="border-amber-200/80 bg-amber-50/30 shadow-sm">
        <CardHeader className="border-b border-amber-200/60 py-3 px-4">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <AlertTriangle className="h-4.5 w-4.5 text-amber-600" />
              <CardTitle className="text-sm font-bold text-cx-ink">
                Action Required: Unsubmitted Attendance Sessions ({missedSessions.length})
              </CardTitle>
            </div>
            <Badge status="ONBOARDING" label="Pending Resolution" />
          </div>
          <CardDescription className="mt-0.5 text-xs text-slate-600">
            Sessions opened but not formally submitted — finalize records for institutional reporting.
          </CardDescription>
        </CardHeader>
        <CardContent className="p-4">
          <div className="divide-y divide-slate-200/80">
            {missedSessions.map((ms) => (
              <div key={ms.id} className="flex items-center justify-between py-2.5">
                <div>
                  <p className="text-xs font-semibold text-cx-ink">
                    {ms.subject_name || ms.subjectName} ({ms.subject_code || ms.subjectCode}) — Section{' '}
                    {ms.section_name || ms.sectionName}
                  </p>
                  <p className="mt-0.5 font-mono text-[11px] text-slate-500">
                    Session Date: {formatDate(ms.session_date)} (
                    {formatTimeRange(ms.start_time || ms.startTime, ms.end_time || ms.endTime)})
                  </p>
                </div>
                <Link href={`/faculty/attendance?sessionId=${ms.id}&slotId=${ms.timetable_entry_id}`}>
                  <Button variant="primary" size="sm" className="h-7 bg-amber-600 text-xs hover:bg-amber-700">
                    Catch-up &amp; Submit
                  </Button>
                </Link>
              </div>
            ))}
          </div>
        </CardContent>
      </Card>
    );
  };

  // Respect widget order for missed-only path when today/upcoming hidden
  const orderedExtras: React.ReactNode[] = [];
  widgetOrder.forEach((widgetId) => {
    if (widgetId === 'missed' && showMissed && !showToday && !showUpcoming) {
      orderedExtras.push(<React.Fragment key="missed-standalone">{renderMissedPanel()}</React.Fragment>);
    }
  });

  return (
    <div className="space-y-6">
      <DeskPageHeader
        eyebrow="Faculty Portal"
        title="Faculty Teaching Workspace"
        description={`Welcome, ${displayName}. Monitor today's classroom sessions, attendance compliance, and schedule delivery across assigned tracks.`}
        actions={
          <>
            <Button
              variant="outline"
              size="sm"
              onClick={() => setIsCustomizeOpen(true)}
              className="text-xs"
            >
              <Sliders className="mr-1.5 h-3.5 w-3.5 text-slate-500" />
              Customize Dashboard
            </Button>
            <Link href="/faculty/sessions">
              <Button variant="outline" size="sm" className="text-xs">
                <History className="mr-1.5 h-4 w-4" />
                My Sessions
              </Button>
            </Link>
            <Link href="/faculty/attendance">
              <Button variant="primary" size="sm" className="text-xs">
                <CalendarCheck2 className="mr-1.5 h-4 w-4" />
                Start Attendance
              </Button>
            </Link>
          </>
        }
      />

      {/* Hero profile & KPI strip (faculty_dashboard_1) */}
      <div className="relative overflow-hidden rounded-2xl border border-slate-200/80 bg-white/90 p-6 shadow-sm backdrop-blur-sm">
        <div className="pointer-events-none absolute -right-24 -top-24 h-80 w-80 rounded-full bg-gradient-to-br from-cx-primary/10 via-violet-500/10 to-transparent blur-3xl" />
        <div className="relative z-10 flex flex-col justify-between gap-6 lg:flex-row lg:items-center">
          <div className="flex items-center gap-4">
            <div className="relative flex-shrink-0">
              <div className="flex h-16 w-16 items-center justify-center rounded-2xl bg-gradient-to-tr from-cx-primary via-violet-600 to-violet-500 text-lg font-bold text-white shadow-md">
                {facultyInitials(displayName) || 'FM'}
              </div>
              <span className="absolute -bottom-1 -right-1 flex h-5 w-5 items-center justify-center rounded-full bg-white shadow-sm">
                <span className="h-3 w-3 animate-pulse rounded-full bg-emerald-500" />
              </span>
            </div>
            <div>
              <h2 className="text-base font-bold text-cx-ink">{displayName}</h2>
              <p className="mt-0.5 text-xs text-slate-500">
                {dayName}, {formatDate(todayDateStr)} · {allAssignedSlots.length} assigned curriculum slots
              </p>
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            <HeroMetric
              label="Today's Slots"
              value={String(todaySlots.length)}
              hint="Scheduled today"
              icon={Calendar}
              tone="primary"
            />
            <HeroMetric
              label="Assigned Slots"
              value={String(allAssignedSlots.length)}
              hint="Curriculum entries"
              icon={Clock}
              tone="secondary"
            />
            <HeroMetric
              label="Open"
              value={String(openCount)}
              hint="Awaiting finalization"
              icon={AlertCircle}
              tone="tertiary"
            />
            <HeroMetric
              label="Submitted"
              value={String(submittedCount)}
              hint="Locked sheets"
              icon={CheckCircle2}
              tone="muted"
            />
          </div>
        </div>
      </div>

      {showMissed && (showToday || showUpcoming) ? renderMissedPanel() : null}
      {orderedExtras}

      {(showToday || showUpcoming) && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          {showToday ? (
            <div className={showUpcoming ? 'lg:col-span-7' : 'lg:col-span-12'}>{renderTodayPanel()}</div>
          ) : null}
          {showUpcoming ? (
            <div className={showToday ? 'lg:col-span-5' : 'lg:col-span-12'}>{renderUpcomingPanel()}</div>
          ) : null}
        </div>
      )}

      <PreferenceModal
        isOpen={isCustomizeOpen}
        onClose={() => setIsCustomizeOpen(false)}
        userId={userId}
        role="faculty"
        tenantId={tenantId}
        onPreferencesSaved={(newPrefs) => setPreferences(newPrefs)}
      />
    </div>
  );
}

function HeroMetric({
  label,
  value,
  hint,
  icon: Icon,
  tone,
}: {
  label: string;
  value: string;
  hint: string;
  icon: React.ComponentType<{ className?: string }>;
  tone: 'primary' | 'secondary' | 'tertiary' | 'muted';
}) {
  const iconTone =
    tone === 'primary'
      ? 'text-cx-primary'
      : tone === 'secondary'
        ? 'text-violet-600'
        : tone === 'tertiary'
          ? 'text-rose-600'
          : 'text-slate-500';
  const hintTone =
    tone === 'primary'
      ? 'text-cx-primary'
      : tone === 'secondary'
        ? 'text-violet-600'
        : tone === 'tertiary'
          ? 'text-rose-600'
          : 'text-slate-500';

  return (
    <div className="flex flex-col justify-between rounded-xl bg-slate-50/90 p-3.5 backdrop-blur-sm">
      <div className="flex items-center justify-between">
        <span className="text-[10px] font-bold uppercase tracking-wider text-slate-500">{label}</span>
        <Icon className={`h-4 w-4 ${iconTone}`} />
      </div>
      <div className="mt-2">
        <div className="text-lg font-bold text-cx-ink">{value}</div>
        <span className={`text-[10px] font-semibold ${hintTone}`}>{hint}</span>
      </div>
    </div>
  );
}

function TodaySlotCard({
  slot,
  isSubmitted,
  isOpen,
}: {
  slot: any;
  isSubmitted: boolean;
  isOpen: boolean;
}) {
  return (
    <div
      className={`flex flex-col gap-3 rounded-2xl p-5 shadow-sm transition-all ${
        isSubmitted
          ? 'border border-emerald-200/80 bg-emerald-50/40'
          : isOpen
            ? 'border border-blue-200/80 bg-blue-50/40'
            : 'border border-slate-200/80 bg-slate-50/70 hover:bg-slate-100/70'
      }`}
    >
      <div className="flex flex-col justify-between gap-2 sm:flex-row sm:items-center">
        <span className="font-mono text-xs font-semibold text-slate-600">
          {formatTimeRange(slot.start_time || slot.startTime, slot.end_time || slot.endTime)}
        </span>
        <Badge
          status={isSubmitted ? 'SUBMITTED' : isOpen ? 'OPEN' : 'DRAFT'}
          label={
            isSubmitted ? 'Submitted & Locked' : isOpen ? 'In Progress' : 'Not Started'
          }
        />
      </div>
      <div>
        <h3 className="text-sm font-bold text-cx-ink">{slot.subject_name || slot.subjectName}</h3>
        <div className="mt-1 flex flex-wrap items-center gap-2 text-xs text-slate-500">
          <span className="rounded bg-slate-100 px-1.5 py-0.5 font-mono text-cx-ink">
            {slot.subject_code || slot.subjectCode}
          </span>
          <span>•</span>
          <span className="font-semibold text-cx-primary">
            {slot.section_name || slot.sectionName || 'All Sections'}
          </span>
        </div>
      </div>
      <div className="flex items-center justify-end gap-2 border-t border-slate-200/60 pt-2">
        <Link href={`/faculty/attendance?slotId=${slot.id}`}>
          <Button
            variant={isSubmitted ? 'outline' : 'primary'}
            size="sm"
            className="h-8 text-xs"
          >
            {isSubmitted ? (
              <>
                <CheckCircle2 className="mr-1 h-3 w-3 text-emerald-600" />
                View Sheet
              </>
            ) : isOpen ? (
              <>
                <Clock className="mr-1 h-3 w-3" />
                Resume
              </>
            ) : (
              <>
                <Play className="mr-1 h-3 w-3" />
                Start Attendance
              </>
            )}
          </Button>
        </Link>
      </div>
    </div>
  );
}

function UpcomingSlotAction({ slotId }: { slotId: string }) {
  return (
    <div className="flex justify-end pt-1">
      <Link href={`/faculty/attendance?slotId=${slotId}`}>
        <Button variant="ghost" size="sm" className="h-7 text-xs text-cx-primary">
          Start Slot <ArrowRight className="ml-1 h-3 w-3" />
        </Button>
      </Link>
    </div>
  );
}