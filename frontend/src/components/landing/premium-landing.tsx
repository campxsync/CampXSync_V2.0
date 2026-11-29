'use client';

import type { ReactNode } from 'react';
import Link from 'next/link';
import type { LucideIcon } from 'lucide-react';
import {
  Activity,
  ArrowRight,
  ArrowUpRight,
  Backpack,
  Badge,
  Banknote,
  BookOpen,
  Bot,
  Building2,
  Calendar,
  ChevronRight,
  CreditCard,
  Database,
  GraduationCap,
  Gavel,
  Globe,
  GraduationCap as AlumniIcon,
  Heart,
  Handshake,
  Network,
  Infinity as InfinityIcon,
  Landmark,
  LineChart,
  Lock,
  Mail,
  MessageCircle,
  Play,
  RefreshCw,
  Shield,
  ShieldCheck,
  Smartphone,
  Sparkles,
  Timer,
  UserCheck,
  Users,
  Workflow,
  Zap,
  Brain,
  GitBranch,
  SlidersHorizontal,
  Radio,
  Gauge,
  Terminal,
  Smile,
  CircleDot,
  FileText,
  FlaskConical,
  Home,
  Briefcase,
  HeartHandshake,
  Scale,
  Webhook,
  Languages,
  Bell,
  Blocks,
} from 'lucide-react';

const DEMO_MAIL = 'mailto:campxsync@gmail.com?subject=CampXSync%20Demo%20Request';

const NAV_LINKS = [
  { href: '#platform', label: 'Platform' },
  { href: '#solutions', label: 'Solutions' },
  { href: '#intelligence', label: 'Intelligence' },
  { href: '#ecosystem', label: 'Ecosystem' },
  { href: '#cta', label: 'Get Started' },
] as const;

const STAKEHOLDERS: {
  title: string;
  copy: string;
  tag: string;
  icon: LucideIcon;
  gradient: string;
  accent: string;
  borderHover: string;
}[] = [
  {
    title: 'Students',
    copy: 'Frictionless degree planning, real-time guidance, and unified campus life at your fingertips.',
    tag: 'Personalized Portal',
    icon: Backpack,
    gradient: 'from-cyan-500 to-blue-500',
    accent: 'text-cyan-600',
    borderHover: 'hover:border-cyan-300',
  },
  {
    title: 'Faculty',
    copy: 'Automated grading workflows, research grant tracking, and instant lecture assistance.',
    tag: 'Smart Gradebook',
    icon: BookOpen,
    gradient: 'from-indigo-500 to-purple-600',
    accent: 'text-indigo-600',
    borderHover: 'hover:border-indigo-300',
  },
  {
    title: 'Administrators',
    copy: 'Zero-silo operations, compliance automation, and cross-departmental telemetry.',
    tag: 'Control Hub',
    icon: Shield,
    gradient: 'from-blue-600 to-cyan-500',
    accent: 'text-blue-600',
    borderHover: 'hover:border-blue-400',
  },
  {
    title: 'Parents',
    copy: 'Transparent milestones, instant fee reconciliations, and academic progress insight.',
    tag: 'Parent Companion',
    icon: Users,
    gradient: 'from-amber-500 to-orange-500',
    accent: 'text-amber-600',
    borderHover: 'hover:border-amber-400',
  },
  {
    title: 'Management',
    copy: 'Executive predictive analytics, institutional ROI metrics, and accreditation readiness.',
    tag: 'Executive Cockpit',
    icon: LineChart,
    gradient: 'from-rose-500 to-pink-600',
    accent: 'text-rose-600',
    borderHover: 'hover:border-pink-400',
  },
  {
    title: 'Alumni',
    copy: 'Lifelong mentorship networks, alumni giving portals, and career advancement hubs.',
    tag: 'Endowment Portal',
    icon: AlumniIcon,
    gradient: 'from-emerald-500 to-teal-600',
    accent: 'text-emerald-600',
    borderHover: 'hover:border-emerald-400',
  },
  {
    title: 'External Partners',
    copy: 'Direct internship pipelines, industrial research sync, and sponsored laboratories.',
    tag: 'Industry Gateway',
    icon: Handshake,
    gradient: 'from-purple-500 to-rose-400',
    accent: 'text-purple-600',
    borderHover: 'hover:border-purple-400',
  },
  {
    title: 'AI Agents',
    copy: 'Autonomous 24/7 student concierge, triage assistants, and proactive predictive alerts.',
    tag: 'Agentic Mesh',
    icon: Bot,
    gradient: 'from-blue-600 via-indigo-600 to-pink-500',
    accent: 'text-blue-600',
    borderHover: 'hover:border-blue-500',
  },
];

const MODULES: {
  title: string;
  copy: string;
  icon: LucideIcon;
  color: string;
  bullets: string[];
}[] = [
  {
    title: 'Admissions & Enrollment',
    copy: 'Lead nurture, dynamic application routing, and instant offer letters.',
    icon: UserCheck,
    color: 'bg-indigo-600 shadow-indigo-200',
    bullets: ['AI Document Verification', 'Predictive Yield Scoring', 'One-Click Seat Acceptance'],
  },
  {
    title: 'Student Information System',
    copy: 'Complete biographical registry, dynamic transcripts, and degree audits.',
    icon: Badge,
    color: 'bg-blue-600 shadow-blue-200',
    bullets: ['Real-time Credits Ledger', 'Automated Hold Governance', 'Verifiable Digital Credentials'],
  },
  {
    title: 'Financial Aid & Billing',
    copy: 'Tuition installment plans, scholarship rules, and reconciliation.',
    icon: Landmark,
    color: 'bg-cyan-600 shadow-cyan-200',
    bullets: ['Automated FAFSA Packets', 'Multi-Currency Gateway', 'Zero-Manual Ledger Sync'],
  },
  {
    title: 'Curriculum & Scheduling',
    copy: 'Algorithmic timetable solver avoiding classroom & instructor clashes.',
    icon: Calendar,
    color: 'bg-sky-500 shadow-sky-200',
    bullets: ['Constraint Optimization AI', 'Syllabus Version Control', 'Dynamic Room Capacity Allocation'],
  },
  {
    title: 'Learning Management & Exams',
    copy: 'Hybrid assessments, proctoring integrations, and grading curves.',
    icon: FileText,
    color: 'bg-violet-600 shadow-violet-200',
    bullets: ['Secure Online Bluebook', 'Rubric-driven Marking', 'Instant Grade Publishing'],
  },
  {
    title: 'Faculty Lifecycle & HR',
    copy: 'Tenure review dossiers, workload tracking, and payroll sync.',
    icon: Users,
    color: 'bg-pink-600 shadow-pink-200',
    bullets: ['Workload Credit Balancing', 'Confidential Peer Appraisals', 'Sabbatical Flow Approvals'],
  },
  {
    title: 'Campus Housing & Facilities',
    copy: 'Dorm lottery assignments, maintenance tickets, and meal plans.',
    icon: Home,
    color: 'bg-amber-500 shadow-amber-200',
    bullets: ['Roommate Matching Algorithm', 'IoT Access Card Sync', 'Dining Hall Flex-Pass Billing'],
  },
  {
    title: 'Research & Grant Management',
    copy: 'Post-award tracking, IRB protocol approvals, and expense logging.',
    icon: FlaskConical,
    color: 'bg-purple-600 shadow-purple-200',
    bullets: ['NSF/NIH Compliance Engine', 'Lab Equipment Booking', 'Patent Pipeline Tracking'],
  },
  {
    title: 'Student Well-being & Care',
    copy: 'Confidential counseling scheduling, early alerts, and wellness checks.',
    icon: Heart,
    color: 'bg-emerald-600 shadow-emerald-200',
    bullets: ['HIPAA-Secured Notes', 'Anonymized Stress Index', 'Multi-Disciplinary Care Triage'],
  },
  {
    title: 'Career Services & Placements',
    copy: 'On-campus recruiting, resume builder, and verified outcome stats.',
    icon: Briefcase,
    color: 'bg-rose-600 shadow-rose-200',
    bullets: ['Recruiter Interview Kiosk', 'Skill Gap Micro-Recommendations', 'First-Destination Reporting'],
  },
  {
    title: 'Alumni & Donor Relations',
    copy: 'Capital campaigns, recurring gifts, and graduate community boards.',
    icon: HeartHandshake,
    color: 'bg-orange-500 shadow-orange-200',
    bullets: ['Smart Endowment Allocator', 'Reunion Engagement CRM', 'Direct Student Mentorship Link'],
  },
  {
    title: 'Statutory Compliance & Audits',
    copy: 'Automated IPEDS, Title IX, FERPA logging, and accreditation bundles.',
    icon: Scale,
    color: 'bg-fuchsia-600 shadow-fuchsia-200',
    bullets: ['One-Click Federal IPEDS Export', 'Immutable Audit Hash Ledger', 'Continuous Accreditation Watchdog'],
  },
];

const COLLEGE_NODES = [
  { name: 'Engineering', copy: 'Strict prerequisite trees, ABET reporting, GPU lab fees.' },
  { name: 'Medicine', copy: 'Clinical rotation hours, HIPAA tier, LCME compliance.' },
  { name: 'Business', copy: 'Executive modular trimesters, corporate sponsorships.' },
  { name: 'School of Law', copy: 'Blind grading curve policies, ABA bar eligibility tracking.' },
];

const ENGINES: {
  title: string;
  copy: string;
  tag: string;
  icon: LucideIcon;
  accent: string;
  borderHover: string;
}[] = [
  {
    title: '1. Context Engine',
    copy: 'Understands holistic student journey, historical sentiment, prerequisites, and individual life constraints.',
    tag: 'Deep Memory Store',
    icon: Brain,
    accent: 'text-blue-400 border-blue-500/30 bg-blue-500/20 text-blue-400',
    borderHover: 'hover:border-blue-500/50',
  },
  {
    title: '2. Knowledge Graph',
    copy: '14M+ institutional entities mapped across credits, prerequisites, faculty research, and laboratory equipment.',
    tag: 'Relational Graph',
    icon: GitBranch,
    accent: 'text-purple-400 border-purple-500/30 bg-purple-500/20 text-purple-400',
    borderHover: 'hover:border-purple-500/50',
  },
  {
    title: '3. Decision Engine',
    copy: 'Dynamic priority weighting, probabilistic intervention triggers, and configurable institutional governance rules.',
    tag: 'Probabilistic Logic',
    icon: SlidersHorizontal,
    accent: 'text-pink-400 border-pink-500/30 bg-pink-500/20 text-pink-400',
    borderHover: 'hover:border-pink-500/50',
  },
  {
    title: '4. Insight Engine',
    copy: 'Real-time cohort retention projections, executive forecasts, and systemic enrollment bottleneck detection.',
    tag: 'Predictive Models',
    icon: Activity,
    accent: 'text-cyan-400 border-cyan-500/30 bg-cyan-500/20 text-cyan-400',
    borderHover: 'hover:border-cyan-500/50',
  },
  {
    title: '5. Action Engine',
    copy: 'Self-executing administrative tasks, automated document dispatch, and autonomous registration hold clearance.',
    tag: 'Auto-Execution',
    icon: Zap,
    accent: 'text-emerald-400 border-emerald-500/30 bg-emerald-500/20 text-emerald-400',
    borderHover: 'hover:border-emerald-500/50',
  },
  {
    title: '6. Notification Engine',
    copy: 'Omnichannel smart delivery, quiet hours logic, and sentiment-aware tone modulation across channels.',
    tag: 'Smart Delivery',
    icon: Radio,
    accent: 'text-amber-400 border-amber-500/30 bg-amber-500/20 text-amber-400',
    borderHover: 'hover:border-amber-500/50',
  },
  {
    title: '7. Workflow Engine',
    copy: 'Visual event-driven BPMN orchestrator with transparent human-in-the-loop fallback and approval chains.',
    tag: 'BPMN Flow',
    icon: Workflow,
    accent: 'text-indigo-400 border-indigo-500/30 bg-indigo-500/20 text-indigo-400',
    borderHover: 'hover:border-indigo-500/50',
  },
  {
    title: '8. Audit & Compliance',
    copy: 'Immutable tamper-proof logs, FERPA/GDPR boundary checks, and strict algorithmic explainability.',
    tag: 'Verifiable Ledger',
    icon: Gavel,
    accent: 'text-rose-400 border-rose-500/30 bg-rose-500/20 text-rose-400',
    borderHover: 'hover:border-rose-500/50',
  },
];

const HUB_SATELLITES = [
  { label: 'Admissions', stat: '3,240 Applicants / hr', icon: UserCheck, position: 'top-0 left-4 sm:left-16', iconBg: 'bg-indigo-50 text-indigo-600', border: 'border-indigo-100' },
  { label: 'Registrar ERP', stat: 'Degree Audits: Instant', icon: Database, position: 'top-0 right-4 sm:right-16', iconBg: 'bg-blue-50 text-blue-600', border: 'border-blue-100' },
  { label: 'Financial Aid', stat: '$14.2M Disbursed Auto', icon: CreditCard, position: 'bottom-0 left-4 sm:left-20', iconBg: 'bg-teal-50 text-teal-600', border: 'border-teal-100' },
  { label: 'LMS & Assessment', stat: '98.4% Quiz Sync Rate', icon: GraduationCap, position: 'bottom-0 right-4 sm:right-20', iconBg: 'bg-pink-50 text-pink-600', border: 'border-pink-100' },
  { label: 'Student Care', stat: 'Zero At-Risk Gaps', icon: Heart, position: 'top-1/2 -translate-y-1/2 left-0 sm:left-4', iconBg: 'bg-amber-50 text-amber-600', border: 'border-amber-100' },
  { label: 'Faculty Ops', stat: '32,100 Grants Active', icon: Badge, position: 'top-1/2 -translate-y-1/2 right-0 sm:right-4', iconBg: 'bg-purple-50 text-purple-600', border: 'border-purple-100' },
];

function BrandMark({ size = 'md' }: { size?: 'sm' | 'md' }) {
  const box = size === 'sm' ? 'h-7 w-7 rounded-lg' : 'h-9 w-9 rounded-xl';
  const icon = size === 'sm' ? 16 : 20;
  return (
    <div className={`${box} bg-gradient-to-br from-blue-600 via-indigo-600 to-purple-600 p-[1.5px] shadow-sm`}>
      <div className={`flex h-full w-full items-center justify-center rounded-[10px] bg-white`}>
        <Network size={icon} className="text-blue-600" aria-hidden />
      </div>
    </div>
  );
}

function GlassPanel({
  className = '',
  children,
  id,
}: {
  className?: string;
  children: ReactNode;
  id?: string;
}) {
  return (
    <div
      id={id}
      className={`rounded-2xl border border-white/90 bg-white/[0.82] shadow-[0_10px_30px_-10px_rgba(37,99,235,0.05),0_4px_6px_-2px_rgba(15,23,42,0.02)] backdrop-blur-[18px] ${className}`}
    >
      {children}
    </div>
  );
}

function DemoCta({ className = '' }: { className?: string }) {
  return (
    <Link
      href={DEMO_MAIL}
      className={`inline-flex items-center gap-2 rounded-full bg-gradient-to-r from-blue-600 via-purple-600 to-pink-500 px-8 py-4 font-label text-[0.9375rem] font-bold text-white shadow-[0_10px_25px_-5px_rgba(124,58,237,0.4)] transition-all hover:scale-[1.02] hover:shadow-[0_15px_30px_-5px_rgba(124,58,237,0.55)] active:scale-[0.98] ${className}`}
    >
      Request a Demo
      <ArrowRight size={18} aria-hidden />
    </Link>
  );
}

function EngineIconBox({ engine }: { engine: (typeof ENGINES)[number] }) {
  const Icon = engine.icon;
  const parts = engine.accent.split(' ');
  const box = parts.filter((p) => p.startsWith('bg-') || p.startsWith('border-')).join(' ');
  const tagColor = parts.find((p) => p.startsWith('text-')) ?? 'text-blue-400';
  return (
    <div className={`mb-4 flex h-10 w-10 items-center justify-center rounded-xl border ${box}`}>
      <Icon size={22} className={tagColor} aria-hidden />
    </div>
  );
}

export function PremiumLanding() {
  return (
    <div
      className="relative min-h-screen overflow-x-hidden bg-[#FAFAFD] text-slate-900 antialiased selection:bg-blue-600 selection:text-white"
      data-testid="premium-landing-root"
    >
      <style>{`
        @keyframes landing-pulse-subtle { 0%, 100% { opacity: 0.8; transform: scale(1); } 50% { opacity: 1; transform: scale(1.04); } }
        @keyframes landing-float-slow { 0%, 100% { transform: translateY(0); } 50% { transform: translateY(-8px); } }
        .landing-pulse-subtle { animation: landing-pulse-subtle 4s ease-in-out infinite; }
        .landing-float-slow { animation: landing-float-slow 6s ease-in-out infinite; }
      `}</style>

      <div className="pointer-events-none fixed inset-0 z-0 overflow-hidden" aria-hidden>
        <div className="landing-pulse-subtle absolute -top-[15%] left-[10%] h-[650px] w-[650px] rounded-full bg-gradient-to-br from-blue-400/20 via-indigo-300/15 to-transparent blur-[130px]" />
        <div className="absolute top-[25%] -right-[10%] h-[600px] w-[600px] rounded-full bg-gradient-to-bl from-purple-400/18 via-pink-300/15 to-transparent blur-[140px]" />
        <div className="absolute top-[60%] left-[-8%] h-[550px] w-[550px] rounded-full bg-gradient-to-tr from-cyan-300/18 via-blue-200/10 to-transparent blur-[130px]" />
      </div>

      <header className="fixed left-0 top-0 z-50 w-full border-b border-slate-200/50 bg-white/80 shadow-sm backdrop-blur-xl">
        <div className="mx-auto flex h-20 max-w-7xl items-center justify-between px-6 lg:px-12">
          <a href="#platform" className="group flex items-center gap-2 font-display text-lg font-bold tracking-tight text-slate-900">
            <BrandMark />
            <span>
              Camp<span className="bg-gradient-to-r from-amber-500 via-orange-500 to-rose-500 bg-clip-text font-extrabold text-transparent">X</span>Sync
            </span>
          </a>
          <nav className="hidden items-center gap-8 md:flex" aria-label="Marketing">
            {NAV_LINKS.map((link, i) => (
              <a
                key={link.href}
                href={link.href}
                className={`font-label text-[0.9375rem] font-semibold transition-colors ${
                  i === 0 ? 'text-blue-600' : 'text-slate-500 hover:text-blue-600'
                }`}
              >
                {link.label}
              </a>
            ))}
          </nav>
          <div className="flex items-center gap-3">
            <Link href="/login" className="font-label text-[0.9375rem] font-semibold text-slate-500 transition-colors hover:text-blue-600" data-testid="landing-sign-in">
              Sign In
            </Link>
            <Link
              href={DEMO_MAIL}
              className="group relative hidden overflow-hidden rounded-full p-[1px] transition-all hover:scale-[1.02] sm:block"
            >
              <span className="absolute inset-0 rounded-full bg-gradient-to-r from-blue-600 via-purple-600 to-pink-500 landing-pulse-subtle" />
              <span className="relative flex items-center gap-1.5 rounded-full bg-white px-5 py-2.5 font-label text-[0.9375rem] shadow-sm">
                <span className="bg-gradient-to-r from-blue-600 to-purple-600 bg-clip-text font-semibold text-transparent">Request a Demo</span>
                <ArrowRight size={16} className="text-purple-600 transition-transform group-hover:translate-x-0.5" aria-hidden />
              </span>
            </Link>
          </div>
        </div>
      </header>

      <main className="relative z-10 scroll-smooth pt-28">
        <section id="platform" className="mx-auto flex max-w-7xl flex-col items-center px-6 pb-16 pt-12 text-center lg:px-12">
          <div className="mb-8 inline-flex items-center gap-2.5 rounded-full border border-blue-500/20 bg-blue-500/10 px-4 py-1.5 shadow-sm backdrop-blur-md">
            <span className="h-2 w-2 animate-pulse rounded-full bg-blue-600 shadow-[0_0_8px_#2563EB]" />
            <span className="font-label text-[0.6875rem] font-bold uppercase tracking-wider text-blue-700">The Next-Gen Campus Operating System</span>
          </div>
          <h1 className="mb-6 max-w-5xl font-display text-4xl font-bold leading-none tracking-tight text-slate-900 sm:text-5xl lg:text-[4rem] lg:leading-[4.5rem]">
            Remember.{' '}
            <span className="bg-gradient-to-r from-blue-600 to-indigo-600 bg-clip-text text-transparent">Understand.</span>{' '}
            <span className="bg-gradient-to-r from-indigo-600 via-purple-600 to-pink-600 bg-clip-text text-transparent">Act.</span>{' '}
            <span className="bg-gradient-to-r from-pink-600 via-rose-500 to-amber-500 bg-clip-text text-transparent">Evolve.</span>
          </h1>
          <p className="mb-10 max-w-3xl text-xl font-normal leading-relaxed text-slate-500">
            The unified intelligence core synchronizing academic lifecycle, multi-college governance, and real-time student success across 150+ campus touchpoints.
          </p>
          <div className="mb-10 flex flex-wrap items-center justify-center gap-4">
            <DemoCta />
            <a
              href="#solutions"
              className="flex items-center gap-2.5 rounded-full border border-slate-200/80 bg-white/80 px-7 py-4 font-label text-[0.9375rem] shadow-sm backdrop-blur-[18px] transition-all hover:scale-[1.02] hover:bg-white"
            >
              <span className="flex h-6 w-6 items-center justify-center rounded-full bg-blue-100 text-blue-600">
                <Play size={14} fill="currentColor" aria-hidden />
              </span>
              Explore the Platform
            </a>
          </div>
          <div className="mb-16 inline-flex flex-wrap items-center justify-center gap-2 rounded-full border border-white/80 bg-white/70 px-6 py-2.5 text-sm text-slate-500 shadow-sm backdrop-blur-md sm:gap-6">
            <span className="flex items-center gap-1.5">
              <CircleDot size={8} className="fill-blue-600 text-blue-600" /> Trusted by <strong>42+ Universities</strong>
            </span>
            <span className="hidden text-slate-300 sm:inline">|</span>
            <span>
              <strong>450,000+</strong> Active Students
            </span>
            <span className="hidden text-slate-300 sm:inline">|</span>
            <span>
              <strong>99.98%</strong> Operational Uptime
            </span>
          </div>

          <GlassPanel className="w-full overflow-hidden rounded-3xl border border-white/90 p-6 shadow-2xl sm:p-10" id="interactive-hub">
            <div className="mb-8 flex flex-wrap items-center justify-between gap-4 border-b border-slate-100 pb-6">
              <div className="flex items-center gap-3">
                <span className="h-3 w-3 animate-ping rounded-full bg-emerald-500" />
                <span className="font-label text-[0.9375rem] font-bold text-slate-900">Campus Neural Fabric — Real-Time Synced Topology</span>
              </div>
              <div className="flex flex-wrap items-center gap-4 text-xs font-medium text-slate-500">
                <span className="flex items-center gap-1.5 rounded-full border border-blue-100 bg-blue-50 px-3 py-1 font-label text-[0.6875rem] font-bold text-blue-700">
                  <Zap size={14} aria-hidden /> Sync Latency: 12ms
                </span>
                <span className="flex items-center gap-1.5 rounded-full border border-purple-100 bg-purple-50 px-3 py-1 font-label text-[0.6875rem] font-bold text-purple-700">
                  <RefreshCw size={14} aria-hidden /> Automated Workflows: 4.8M/mo
                </span>
              </div>
            </div>
            <div className="relative flex h-[400px] w-full items-center justify-center">
              <div className="landing-pulse-subtle pointer-events-none absolute h-[360px] w-[360px] rounded-full border border-blue-400/15" />
              <div className="pointer-events-none absolute h-[520px] w-[520px] rounded-full border border-purple-400/10" />
              <div className="landing-float-slow relative z-20 h-44 w-44 rounded-3xl bg-gradient-to-tr from-blue-600 via-indigo-600 to-rose-500 p-[2px] shadow-[0_0_50px_rgba(99,102,241,0.35)]">
                <div className="flex h-full w-full flex-col items-center justify-center rounded-[22px] bg-white p-4 text-center">
                  <div className="mb-2 flex h-12 w-12 items-center justify-center rounded-2xl bg-gradient-to-tr from-blue-600 to-purple-600 text-white shadow-md">
                    <InfinityIcon size={26} aria-hidden />
                  </div>
                  <h4 className="font-display text-xl font-bold leading-tight text-slate-900">CampX Core</h4>
                  <p className="mt-0.5 font-label text-[0.6875rem] font-bold uppercase tracking-wider text-purple-600">Sync State: Active</p>
                </div>
              </div>
              {HUB_SATELLITES.map((sat) => {
                const SatIcon = sat.icon;
                return (
                  <div
                    key={sat.label}
                    className={`absolute z-20 flex items-center gap-3 rounded-2xl border bg-white/95 p-3.5 shadow-lg backdrop-blur-[24px] transition-all hover:scale-105 ${sat.position} ${sat.border}`}
                  >
                    <div className={`flex h-10 w-10 items-center justify-center rounded-xl shadow-inner ${sat.iconBg}`}>
                      <SatIcon size={20} aria-hidden />
                    </div>
                    <div className="text-left">
                      <p className="font-label text-[0.6875rem] uppercase text-slate-400">{sat.label}</p>
                      <p className="font-label text-[0.8125rem] font-bold text-slate-900">{sat.stat}</p>
                    </div>
                  </div>
                );
              })}
              <svg className="pointer-events-none absolute inset-0 h-full w-full" aria-hidden>
                <defs>
                  <linearGradient id="beamGrad" x1="0%" x2="100%" y1="0%" y2="100%">
                    <stop offset="0%" stopColor="#3B82F6" stopOpacity="0.4" />
                    <stop offset="50%" stopColor="#8B5CF6" stopOpacity="0.6" />
                    <stop offset="100%" stopColor="#EC4899" stopOpacity="0.4" />
                  </linearGradient>
                </defs>
                <line x1="20%" y1="15%" x2="50%" y2="50%" stroke="url(#beamGrad)" strokeWidth="2" strokeDasharray="4 4" />
                <line x1="80%" y1="15%" x2="50%" y2="50%" stroke="url(#beamGrad)" strokeWidth="2" strokeDasharray="4 4" />
                <line x1="20%" y1="85%" x2="50%" y2="50%" stroke="url(#beamGrad)" strokeWidth="2" strokeDasharray="4 4" />
                <line x1="80%" y1="85%" x2="50%" y2="50%" stroke="url(#beamGrad)" strokeWidth="2" strokeDasharray="4 4" />
                <line x1="10%" y1="50%" x2="50%" y2="50%" stroke="url(#beamGrad)" strokeWidth="2" strokeDasharray="4 4" />
                <line x1="90%" y1="50%" x2="50%" y2="50%" stroke="url(#beamGrad)" strokeWidth="2" strokeDasharray="4 4" />
              </svg>
            </div>
          </GlassPanel>
        </section>

        <section id="solutions" className="border-y border-slate-100/80 bg-white/60 py-16 backdrop-blur-md">
          <div className="mx-auto max-w-7xl px-6 lg:px-12">
            <div className="mx-auto mb-12 max-w-3xl text-center">
              <p className="mb-2 font-label text-[0.6875rem] font-bold uppercase tracking-wider text-purple-600">Omnipresent Campus Intelligence</p>
              <h2 className="font-display text-3xl font-bold text-slate-900 sm:text-4xl">Built for every stakeholder across the academic continuum</h2>
              <p className="mt-3 text-base text-slate-500">
                CampXSync eliminates context-switching with role-tailored real-time workspaces that keep all roles synchronized.
              </p>
            </div>
            <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-4">
              {STAKEHOLDERS.map((card) => {
                const Icon = card.icon;
                return (
                  <GlassPanel key={card.title} className={`group flex flex-col justify-between p-6 transition-all duration-300 hover:shadow-xl ${card.borderHover}`}>
                    <div>
                      <div className={`mb-4 flex h-12 w-12 items-center justify-center rounded-xl bg-gradient-to-tr ${card.gradient} text-white shadow-sm transition-transform group-hover:scale-110`}>
                        <Icon size={24} aria-hidden />
                      </div>
                      <h3 className="mb-2 font-display text-xl font-bold text-slate-900">
                        {card.title}
                        {card.title === 'AI Agents' ? (
                          <span className="ml-1.5 rounded bg-purple-100 px-1.5 py-0.5 text-[10px] font-bold uppercase text-purple-700">Autonomous</span>
                        ) : null}
                      </h3>
                      <p className="text-sm leading-relaxed text-slate-500">{card.copy}</p>
                    </div>
                    <div className={`mt-4 flex items-center justify-between border-t border-slate-100 pt-3 font-label text-[0.6875rem] font-bold ${card.accent}`}>
                      <span>{card.tag}</span>
                      <ChevronRight size={16} className="transition-transform group-hover:translate-x-1" aria-hidden />
                    </div>
                  </GlassPanel>
                );
              })}
            </div>
          </div>
        </section>

        <section className="bg-slate-50/40 py-16" id="modules">
          <div className="mx-auto max-w-7xl px-6 lg:px-12">
            <div className="mb-12 flex flex-col justify-between gap-6 md:flex-row md:items-end">
              <div>
                <p className="mb-2 font-label text-[0.6875rem] font-bold uppercase tracking-wider text-blue-700">Modular Operating Grid</p>
                <h2 className="max-w-xl font-display text-3xl font-bold text-slate-900 sm:text-4xl">12 Autonomous Modules. One Unified Nervous System.</h2>
              </div>
              <p className="max-w-md text-base text-slate-500">
                Activate modules independently or harmonize them as a singular orchestrator. Zero data fragmentation guaranteed.
              </p>
            </div>
            <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4">
              {MODULES.map((mod) => {
                const ModIcon = mod.icon;
                const dot = mod.color.replace('bg-', 'bg-').split(' ')[0];
                return (
                  <div key={mod.title} className="group relative rounded-2xl bg-white p-6 shadow-sm transition-all duration-300 hover:-translate-y-1 hover:shadow-xl">
                    <div className={`mb-4 flex h-10 w-10 items-center justify-center rounded-xl text-white shadow-md ${mod.color}`}>
                      <ModIcon size={20} aria-hidden />
                    </div>
                    <h4 className="mb-2 font-display text-xl font-bold text-slate-900">{mod.title}</h4>
                    <p className="mb-4 text-sm text-slate-500">{mod.copy}</p>
                    <ul className="space-y-1.5 text-xs text-slate-600 opacity-90 transition-opacity group-hover:opacity-100">
                      {mod.bullets.map((b) => (
                        <li key={b} className="flex items-center gap-1.5">
                          <span className={`h-1 w-1 rounded-full ${dot}`} />
                          {b}
                        </li>
                      ))}
                    </ul>
                  </div>
                );
              })}
            </div>
          </div>
        </section>

        <section className="relative mx-auto max-w-7xl px-6 py-20 lg:px-12">
          <div className="mx-auto mb-16 max-w-3xl text-center">
            <p className="mb-2 font-label text-[0.6875rem] font-bold uppercase tracking-wider text-purple-600">Federated Multi-Tenant Topology</p>
            <h2 className="font-display text-3xl font-bold text-slate-900 sm:text-4xl">One Institute Governing Many Colleges</h2>
            <p className="mt-3 text-lg text-slate-500">
              Maintain central provost sovereignty while granting autonomous schools their own grading curves, custom calendars, and departmental budgets.
            </p>
          </div>
          <div className="grid grid-cols-1 items-stretch gap-10 lg:grid-cols-2">
            <GlassPanel className="relative flex flex-col justify-between border border-blue-100/80 p-8 sm:p-10">
              <span className="absolute -top-3 left-8 rounded-full bg-blue-600 px-4 py-1 font-label text-[0.6875rem] font-bold text-white shadow-md">
                Central University Governance
              </span>
              <div>
                <div className="mb-6 mt-2 flex items-center gap-3">
                  <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-blue-50 text-blue-600">
                    <Building2 size={26} aria-hidden />
                  </div>
                  <div>
                    <h3 className="font-display text-xl font-bold text-slate-900">Provost &amp; Executive Control</h3>
                    <p className="text-xs text-slate-500">Universal policies · Institutional Data Lake</p>
                  </div>
                </div>
                <GovernanceItems />
              </div>
              <FederationStatusBar variant="central" />
            </GlassPanel>
            <GlassPanel className="relative flex flex-col justify-between border border-purple-100/80 p-8 sm:p-10">
              <span className="absolute -top-3 left-8 rounded-full bg-purple-600 px-4 py-1 font-label text-[0.6875rem] font-bold text-white shadow-md">
                Autonomous College Nodes
              </span>
              <div>
                <div className="mb-6 mt-2 flex items-center gap-3">
                  <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-purple-50 text-purple-600">
                    <Landmark size={26} aria-hidden />
                  </div>
                  <div>
                    <h3 className="font-display text-xl font-bold text-slate-900">Sub-College Independence</h3>
                    <p className="text-xs text-slate-500">Autonomous schemas · Custom timelines</p>
                  </div>
                </div>
                <div className="mb-8 grid grid-cols-2 gap-3.5">
                  {COLLEGE_NODES.map((node) => (
                    <div key={node.name} className="rounded-2xl border border-slate-100 bg-white/80 p-4 transition-colors hover:border-purple-200">
                      <div className="mb-2 flex items-center justify-between">
                        <span className="font-label text-[0.8125rem] font-bold text-slate-900">{node.name}</span>
                        <span className="h-2 w-2 rounded-full bg-emerald-500" />
                      </div>
                      <p className="text-xs leading-tight text-slate-500">{node.copy}</p>
                    </div>
                  ))}
                </div>
              </div>
              <FederationStatusBar variant="college" />
            </GlassPanel>
          </div>
        </section>

        <section id="intelligence" className="relative overflow-hidden bg-gradient-to-b from-[#0B0F19] via-[#131127] to-[#1E1035] py-20 text-white">
          <div className="pointer-events-none absolute -left-32 -top-32 h-96 w-96 rounded-full bg-purple-600/25 blur-[120px]" aria-hidden />
          <div className="pointer-events-none absolute -right-32 top-1/2 h-96 w-96 rounded-full bg-pink-600/20 blur-[140px]" aria-hidden />
          <div className="relative z-10 mx-auto max-w-7xl px-6 lg:px-12">
            <div className="mx-auto mb-16 max-w-3xl text-center">
              <div className="mb-4 inline-flex items-center gap-2 rounded-full border border-white/15 bg-white/10 px-3.5 py-1.5 backdrop-blur-md">
                <span className="h-2 w-2 animate-pulse rounded-full bg-pink-500" />
                <span className="font-label text-[0.6875rem] font-bold uppercase tracking-wider text-pink-300">Autonomous Decision Infrastructure</span>
              </div>
              <h2 className="mb-4 font-display text-3xl font-bold tracking-tight sm:text-5xl">
                AI-driven at its Core.{' '}
                <span className="bg-gradient-to-r from-blue-400 via-purple-300 to-pink-400 bg-clip-text text-transparent">Autonomous by Design.</span>
              </h2>
              <p className="text-lg text-slate-300">
                CampXSync isn&apos;t an ERP with a chatbot skin. Eight dedicated neural engines listen, deliberate, and enact administrative actions without human friction.
              </p>
            </div>
            <div className="mb-14 grid grid-cols-1 gap-5 md:grid-cols-2 lg:grid-cols-4">
              {ENGINES.map((engine) => {
                const tagColor = engine.accent.split(' ').find((p) => p.startsWith('text-')) ?? 'text-blue-400';
                return (
                  <div
                    key={engine.title}
                    className={`rounded-2xl border border-white/10 bg-slate-900/70 p-6 backdrop-blur-[20px] transition-all duration-300 hover:-translate-y-1 ${engine.borderHover}`}
                  >
                    <EngineIconBox engine={engine} />
                    <h4 className="mb-2 font-display text-xl font-bold text-white">{engine.title}</h4>
                    <p className="mb-3 text-sm leading-relaxed text-slate-300">{engine.copy}</p>
                    <div className={`flex items-center gap-1 text-xs font-semibold ${tagColor}`}>
                      <span>{engine.tag}</span>
                      <ArrowUpRight size={14} aria-hidden />
                    </div>
                  </div>
                );
              })}
            </div>
            <div className="w-full py-4">
              <div className="relative h-1.5 w-full overflow-hidden rounded-full bg-white/10">
                <div className="absolute inset-0 rounded-full bg-gradient-to-r from-blue-500 via-purple-500 via-pink-500 to-amber-500 opacity-80" />
              </div>
              <div className="mt-3 flex flex-wrap justify-between gap-2 font-mono text-xs text-slate-400">
                <span>INPUT: Raw Student Events</span>
                <span className="text-purple-300">Continuous Event Bus · Latency &lt; 20ms</span>
                <span>OUTPUT: Autonomous Actions</span>
              </div>
            </div>
          </div>
        </section>

        <section id="ecosystem" className="border-y border-slate-100 bg-white py-12">
          <div className="mx-auto max-w-7xl px-6 text-center lg:px-12">
            <p className="mb-2 font-label text-[0.6875rem] font-bold uppercase tracking-wider text-blue-700">Zero Rip-And-Replace</p>
            <h2 className="font-display text-3xl font-bold text-slate-900">Works with your existing technology stack</h2>
            <p className="mx-auto mt-2 max-w-2xl text-base text-slate-500">
              CampXSync acts as connective nervous tissue above your legacy ERPs, payment gateways, and federal reporting systems.
            </p>
            <div className="mt-10 flex flex-wrap justify-center gap-3">
              {['Canvas LMS', 'Ellucian Banner', 'Workday Student', 'Stripe Connect', 'Snowflake Data'].map((name) => (
                <span key={name} className="rounded-full border border-slate-200 bg-slate-50 px-4 py-2 text-xs font-semibold text-slate-700">
                  {name}
                </span>
              ))}
            </div>
          </div>
        </section>

        <section id="cta" className="relative overflow-hidden bg-gradient-to-b from-[#FAFAFD] via-blue-50/30 to-white py-20">
          <div className="relative z-10 mx-auto max-w-7xl px-6 lg:px-12">
            <div className="mx-auto max-w-4xl text-center">
              <h2 className="font-display text-3xl font-bold leading-tight tracking-tight text-slate-900 sm:text-5xl">
                Intelligently connecting education.{' '}
                <span className="bg-gradient-to-r from-blue-600 via-purple-600 to-rose-500 bg-clip-text text-transparent">
                  Today. Tomorrow. Together.
                </span>
              </h2>
              <p className="mx-auto mt-4 max-w-2xl text-lg text-slate-500">
                Schedule an institutional strategy walkthrough tailored to your multi-college topology, accreditation cycle, and legacy ERP environment.
              </p>
              <div className="mt-10 flex flex-wrap items-center justify-center gap-4">
                <DemoCta />
                <Link
                  href="/login"
                  className="rounded-full border border-slate-200 bg-white px-8 py-4 font-label text-[0.9375rem] font-semibold text-slate-900 shadow-sm transition-all hover:scale-[1.02] hover:border-blue-300"
                  data-testid="landing-cta-sign-in"
                >
                  Sign In to Workspace
                </Link>
              </div>
              <p className="mt-6 text-xs text-slate-500">Join 42+ leading universities already transforming their campuses with CampXSync.</p>
            </div>
          </div>
        </section>
      </main>

      <footer className="w-full border-t border-slate-200/60 bg-slate-50">
        <div className="mx-auto flex w-full max-w-7xl flex-col items-center justify-between gap-8 px-6 py-16 md:flex-row lg:px-12">
          <div className="flex flex-col items-center text-center md:items-start md:text-left">
            <a href="#platform" className="mb-2 flex items-center gap-2 font-display text-lg font-bold text-slate-900">
              <BrandMark size="sm" />
              <span>
                Camp<span className="bg-gradient-to-r from-amber-500 to-orange-500 bg-clip-text text-transparent">X</span>Sync
              </span>
            </a>
            <p className="max-w-sm text-sm text-slate-500">© 2025 CampXSync Inc. All rights reserved. Intelligently connecting education.</p>
          </div>
          <nav className="flex flex-wrap items-center justify-center gap-6" aria-label="Footer">
            <Link href="/login" className="font-label text-[0.8125rem] text-slate-500 transition-colors hover:text-blue-600">
              Sign In
            </Link>
            <a href={DEMO_MAIL} className="font-label text-[0.8125rem] text-slate-500 transition-colors hover:text-blue-600">
              Contact Sales
            </a>
            <span className="flex items-center gap-1.5 font-label text-[0.8125rem] text-slate-500">
              <span className="h-2 w-2 animate-pulse rounded-full bg-emerald-500" /> Status
            </span>
          </nav>
        </div>
      </footer>
    </div>
  );
}

const GOVERNANCE_ITEMS = [
  { title: 'Global Policy Enforcement', copy: 'Uniform Title IX, FERPA protocols, and minimum graduation thresholds pushed dynamically.', icon: ShieldCheck },
  { title: 'Federated Campus Data Lake', copy: 'Consolidated longitudinal student profiles without copying sensitive records across silos.', icon: Database },
  { title: 'Master Single Sign-On (SSO)', copy: 'Central Okta/Azure AD syncing privileges across every subsidiary college instantaneously.', icon: Lock },
] as const;

function GovernanceItems() {
  return (
    <div className="mb-8 space-y-4">
      {GOVERNANCE_ITEMS.map((item) => {
        const ItemIcon = item.icon;
        return (
          <div key={item.title} className="flex items-start gap-3 rounded-xl border border-slate-100 bg-white/70 p-4">
            <ItemIcon size={20} className="mt-0.5 shrink-0 text-blue-600" aria-hidden />
            <div>
              <h4 className="font-label text-[0.8125rem] font-bold text-slate-900">{item.title}</h4>
              <p className="text-sm text-slate-500">{item.copy}</p>
            </div>
          </div>
        );
      })}
    </div>
  );
}

function FederationStatusBar({ variant }: { variant: 'central' | 'college' }) {
  const isBlue = variant === 'central';
  return (
    <div
      className={`flex items-center justify-between rounded-2xl border p-4 ${
        isBlue ? 'mt-6 border-blue-100 bg-blue-50/70' : 'border-purple-100 bg-purple-50/70'
      }`}
    >
      <span className={`text-xs font-semibold ${isBlue ? 'text-blue-800' : 'text-purple-800'}`}>
        {isBlue ? 'Master Governance Health: Synchronized' : 'Departmental Autonomy Index: 100% Flexible'}
      </span>
      <span className={`flex items-center gap-1 text-xs font-bold ${isBlue ? 'text-blue-600' : 'text-purple-600'}`}>
        {isBlue ? (
          <>
            <span className="h-2 w-2 animate-pulse rounded-full bg-blue-600" /> 0 Sync Conflicts
          </>
        ) : (
          '4 of 4 Nodes Active'
        )}
      </span>
    </div>
  );
}