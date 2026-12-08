'use client';

import React, { useCallback, useEffect, useState } from 'react';

type TabKey =
  | 'overview'
  | 'search'
  | 'checklist'
  | 'history'
  | 'evidence'
  | 'remediation'
  | 'notes'
  | 'export'
  | 'synthetic';

interface OverviewData {
  service?: string;
  collegeId?: string;
  roleCode?: string;
  allowlist?: string[];
  activeEntryPoints?: string[];
  gatedCapabilities?: Array<{ id: string; label: string; status: string; reason?: string }>;
  historyEnabled?: boolean;
  emptyAuditMessage?: string;
  unavailableAuditMessage?: string;
  emptyChecklistMessage?: string;
  unavailableChecklistMessage?: string;
  syntheticFixtureEnabled?: boolean;
  fixtureBanner?: string;
}

interface AuditItem {
  eventId: string;
  eventTime?: string;
  actor?: string;
  action?: string;
  resourceType?: string;
  outcome?: string;
  collegeId?: string;
}

interface ControlItem {
  controlId: string;
  code?: string;
  title?: string;
  version?: string;
  publicationStatus?: string;
  area?: string;
  mandatoryOptional?: string;
}

function sourceStatusClass(httpOk: boolean, sourceStatus?: string) {
  if (!httpOk || sourceStatus === 'UNAVAILABLE') return 'border-red-200 bg-red-50 text-red-900';
  return 'border-slate-200 bg-slate-50 text-slate-800';
}

export default function CollegeAuditCompliancePage() {
  const [activeTab, setActiveTab] = useState<TabKey>('overview');
  const [loading, setLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [overview, setOverview] = useState<OverviewData | null>(null);
  const [auditMessage, setAuditMessage] = useState<string | null>(null);
  const [auditUnavailable, setAuditUnavailable] = useState(false);
  const [auditItems, setAuditItems] = useState<AuditItem[]>([]);
  const [auditDetail, setAuditDetail] = useState<Record<string, unknown> | null>(null);
  const [checklistMessage, setChecklistMessage] = useState<string | null>(null);
  const [checklistUnavailable, setChecklistUnavailable] = useState(false);
  const [checklistItems, setChecklistItems] = useState<ControlItem[]>([]);
  const [historyMsg, setHistoryMsg] = useState<string | null>(null);
  const [historyItems, setHistoryItems] = useState<unknown[]>([]);
  const [workflowMsg, setWorkflowMsg] = useState<string | null>(null);
  const [scenario, setScenario] = useState<'success' | 'empty' | 'unavailable'>('success');
  const [actionMsg, setActionMsg] = useState<string | null>(null);

  // Evidence form
  const [controlRef, setControlRef] = useState('SEC-CTRL-001');
  const [fileName, setFileName] = useState('evidence.pdf');
  const [evidenceB64, setEvidenceB64] = useState('');
  const [lastSubmissionId, setLastSubmissionId] = useState('');
  const [lastDocumentId, setLastDocumentId] = useState('');
  const [reviewerUserId, setReviewerUserId] = useState('');
  const [reviewDecision, setReviewDecision] = useState('ACCEPTED');
  const [reviewReason, setReviewReason] = useState('Meets published control evidence requirement');
  const [issueDescription, setIssueDescription] = useState('Gap against SEC-CTRL-001 MFA control');
  const [remediationId, setRemediationId] = useState('');
  const [noteBody, setNoteBody] = useState('');
  const [investigationRef, setInvestigationRef] = useState('INV-CADM07-001');

  const loadOverview = useCallback(async () => {
    setLoading(true);
    setErrorMsg(null);
    try {
      const ovRes = await fetch('/api/college/audit-compliance?view=overview', { cache: 'no-store' });
      const ovBody = await ovRes.json().catch(() => ({}));
      if (!ovRes.ok) {
        setErrorMsg(ovBody.message || 'Access denied or Audit & Compliance service unavailable.');
        setOverview(null);
        return;
      }
      setOverview(ovBody);
    } catch {
      setErrorMsg('Unable to reach Audit & Compliance service.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadOverview();
  }, [loadOverview]);

  async function loadRealAuditSearch() {
    setActionMsg(null);
    setAuditUnavailable(false);
    const res = await fetch('/api/college/audit-compliance?view=audit-search&page=1&pageSize=25', {
      cache: 'no-store',
    });
    const body = await res.json().catch(() => ({}));
    if (res.status === 503 || body.sourceStatus === 'UNAVAILABLE' || body.httpSuccess === false) {
      setAuditUnavailable(true);
      setAuditMessage(body.message || overview?.unavailableAuditMessage || 'Audit source unavailable.');
      setAuditItems([]);
      return;
    }
    if (!res.ok) {
      setAuditMessage(body.message || 'Audit search refused.');
      setAuditItems([]);
      return;
    }
    const items = Array.isArray(body.items) ? body.items : [];
    setAuditItems(items);
    setAuditMessage(
      body.message ||
        (items.length === 0
          ? overview?.emptyAuditMessage || 'No college-scoped audit events matched.'
          : `Loaded ${items.length} college-scoped audit event(s).`)
    );
  }

  async function openAuditDetail(eventId: string) {
    const res = await fetch(
      `/api/college/audit-compliance?view=audit-detail&eventId=${encodeURIComponent(eventId)}`,
      { cache: 'no-store' }
    );
    const body = await res.json().catch(() => ({}));
    setAuditDetail(body);
  }

  async function loadRealChecklist() {
    setActionMsg(null);
    setChecklistUnavailable(false);
    const res = await fetch('/api/college/audit-compliance?view=checklist&page=1&pageSize=25', {
      cache: 'no-store',
    });
    const body = await res.json().catch(() => ({}));
    if (res.status === 503 || body.sourceStatus === 'UNAVAILABLE' || body.httpSuccess === false) {
      setChecklistUnavailable(true);
      setChecklistMessage(
        body.message || overview?.unavailableChecklistMessage || 'Control catalogue unavailable.'
      );
      setChecklistItems([]);
      return;
    }
    if (!res.ok) {
      setChecklistMessage(body.message || 'Checklist refused.');
      setChecklistItems([]);
      return;
    }
    setChecklistMessage(body.message || null);
    setChecklistItems(Array.isArray(body.items) ? body.items : []);
  }

  async function loadHistory() {
    const res = await fetch('/api/college/audit-compliance?view=history&page=1&pageSize=25', {
      cache: 'no-store',
    });
    const body = await res.json().catch(() => ({}));
    if (!res.ok) {
      setHistoryMsg(body.message || 'History access denied.');
      setHistoryItems([]);
      return;
    }
    setHistoryMsg(body.message || (body.scopeMode ? `Scope: ${body.scopeMode}` : null));
    setHistoryItems(Array.isArray(body.items) ? body.items : []);
  }

  async function postAction(action: string, payload: Record<string, unknown> = {}) {
    setWorkflowMsg(null);
    const res = await fetch('/api/college/audit-compliance', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action, payload }),
    });
    const body = await res.json().catch(() => ({}));
    setWorkflowMsg(
      res.ok
        ? JSON.stringify(body)
        : `${body.error || res.status}: ${body.message || 'Request failed'}`
    );
    return { res, body };
  }

  async function onFileSelected(file: File | null) {
    if (!file) {
      setEvidenceB64('');
      return;
    }
    setFileName(file.name);
    const buf = await file.arrayBuffer();
    const bytes = new Uint8Array(buf);
    let binary = '';
    for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
    setEvidenceB64(btoa(binary));
  }

  async function submitEvidence() {
    const mimeType =
      fileName.toLowerCase().endsWith('.png')
        ? 'image/png'
        : fileName.toLowerCase().endsWith('.jpg') || fileName.toLowerCase().endsWith('.jpeg')
          ? 'image/jpeg'
          : fileName.toLowerCase().endsWith('.webp')
            ? 'image/webp'
            : 'application/pdf';
    const contentBase64 =
      evidenceB64 ||
      btoa('%PDF-1.4\n%CADM07-DEMO-EVIDENCE\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n');
    const binary = atob(contentBase64);
    const sizeBytes = binary.length;
    const { res, body } = await postAction('evidence-submit', {
      controlRef,
      controlVersion: '1',
      fileName,
      mimeType,
      sizeBytes,
      contentBase64,
    });
    if (res.ok && body.submissionId) setLastSubmissionId(String(body.submissionId));
    if (res.ok && body.documentId) setLastDocumentId(String(body.documentId));
  }

  async function grantReviewer() {
    if (!reviewerUserId) {
      setWorkflowMsg('Enter grantee user id for reviewer assignment.');
      return;
    }
    await postAction('authority-grant', {
      granteeUserId: reviewerUserId,
      purpose: 'EVIDENCE_REVIEWER',
    });
  }

  async function grantApprover() {
    if (!reviewerUserId) {
      setWorkflowMsg('Enter grantee user id for approver assignment.');
      return;
    }
    await postAction('authority-grant', {
      granteeUserId: reviewerUserId,
      purpose: 'EVIDENCE_APPROVER',
    });
  }

  async function reviewEvidence() {
    await postAction('evidence-review', {
      submissionId: lastSubmissionId,
      decision: reviewDecision,
      reason: reviewReason,
    });
  }

  async function approveEvidence() {
    await postAction('evidence-approve', {
      submissionId: lastSubmissionId,
      outcome: reviewDecision === 'REJECTED' ? 'REJECTED' : 'ACCEPTED',
      reason: reviewReason,
    });
  }

  async function downloadEvidence() {
    await postAction('evidence-download', { submissionId: lastSubmissionId });
  }

  async function exportZip() {
    // Scope ZIP to authorised entries for the active submission when known.
    // Unscoped college-wide export fails closed if any historical orphan object is missing.
    const payload: Record<string, unknown> = {};
    if (lastDocumentId) {
      payload.documentIds = [lastDocumentId];
    } else if (lastSubmissionId) {
      payload.submissionIds = [lastSubmissionId];
    }
    await postAction('export', payload);
  }

  async function createRemediation() {
    const { res, body } = await postAction('remediation', {
      controlRef,
      controlVersion: '1',
      issueDescription,
      evidenceSubmissionId: lastSubmissionId || undefined,
    });
    if (res.ok && body.remediationId) setRemediationId(String(body.remediationId));
  }

  async function transitionRemediation(toStatus: string) {
    await postAction('remediation-transition', {
      remediationId,
      toStatus,
      comment: `transition to ${toStatus}`,
      assigneeUserId: reviewerUserId || undefined,
      resolutionDetails: toStatus === 'CLOSED' ? 'Control evidence accepted; gap closed.' : undefined,
    });
  }

  async function createNote() {
    await postAction('notes-create', {
      investigationRef,
      controlRef,
      body: noteBody || 'Confidential investigation note (CADM-07).',
    });
  }

  async function tryMutateAudit() {
    const res = await fetch('/api/college/audit-compliance', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        action: 'mutate-audit',
        eventId: '00000000-0000-0000-0000-000000000099',
        payload: { outcome: 'TAMPERED' },
      }),
    });
    const body = await res.json().catch(() => ({}));
    setActionMsg(body.message || 'Mutation refused.');
  }

  async function runSyntheticAuditSearch() {
    setActionMsg(null);
    const res = await fetch(
      `/api/college/audit-compliance?view=synthetic-audit&scenario=${encodeURIComponent(scenario)}&page=1&pageSize=25`,
      { cache: 'no-store' }
    );
    const body = await res.json().catch(() => ({}));
    setAuditMessage(body.message || null);
    setAuditItems(Array.isArray(body.items) ? body.items : []);
  }

  async function runSyntheticChecklist() {
    setActionMsg(null);
    const res = await fetch(
      `/api/college/audit-compliance?view=synthetic-checklist&scenario=${encodeURIComponent(scenario)}&page=1&pageSize=25`,
      { cache: 'no-store' }
    );
    const body = await res.json().catch(() => ({}));
    setChecklistMessage(body.message || null);
    setChecklistItems(Array.isArray(body.items) ? body.items : []);
  }

  const tabs: { key: TabKey; label: string; show: boolean }[] = [
    { key: 'overview', label: 'Overview', show: true },
    { key: 'search', label: 'Audit Event Search', show: true },
    { key: 'checklist', label: 'Published Control Checklist', show: true },
    { key: 'history', label: 'Activity History', show: true },
    { key: 'evidence', label: 'Evidence', show: true },
    { key: 'remediation', label: 'Remediation', show: true },
    { key: 'notes', label: 'Investigation Notes', show: true },
    { key: 'export', label: 'Download / Export', show: true },
    {
      key: 'synthetic',
      label: 'Synthetic Verification',
      show: Boolean(overview?.syntheticFixtureEnabled),
    },
  ];

  return (
    <div className="min-h-screen bg-[#F4F7FB] p-6" data-testid="cadm07-audit-compliance-page">
      <div className="mx-auto max-w-6xl space-y-6">
        <div className="rounded-2xl bg-white p-6 shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-4">
            <div>
              <h1 className="text-2xl font-semibold text-slate-900">College Audit &amp; Compliance</h1>
              <p className="mt-1 text-sm text-slate-600">
                College-scoped Audit &amp; Compliance (CADM-07). Enforcement remains in Java, Shared Audit,
                IADM-07 and STM-06 — this desk only orchestrates authorised workflows.
              </p>
            </div>
            {overview && (
              <span
                className="rounded-full bg-slate-100 px-3 py-1 text-xs font-medium text-slate-700"
                data-testid="cadm07-role-badge"
              >
                Role: {overview.roleCode} · Scope: College
              </span>
            )}
          </div>
        </div>

        {loading && (
          <div className="rounded-2xl bg-white p-6 text-sm text-slate-600 shadow-sm">
            Loading Audit &amp; Compliance desk...
          </div>
        )}

        {!loading && errorMsg && (
          <div
            className="rounded-2xl border border-red-200 bg-red-50 p-6 text-sm text-red-800"
            data-testid="cadm07-access-denied"
          >
            {errorMsg}
          </div>
        )}

        {!loading && !errorMsg && overview && (
          <>
            <div className="flex flex-wrap gap-2" data-testid="cadm07-tabs">
              {tabs
                .filter((t) => t.show)
                .map((t) => (
                  <button
                    key={t.key}
                    type="button"
                    data-testid={`cadm07-tab-${t.key}`}
                    onClick={() => setActiveTab(t.key)}
                    className={`rounded-xl px-4 py-2 text-sm font-medium transition ${
                      activeTab === t.key
                        ? 'bg-[#1F6FEB] text-white'
                        : 'bg-white text-slate-700 hover:bg-slate-100'
                    }`}
                  >
                    {t.label}
                  </button>
                ))}
            </div>

            {actionMsg && (
              <div
                className="rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-sm text-blue-900"
                data-testid="cadm07-action-message"
              >
                {actionMsg}
              </div>
            )}

            {workflowMsg && (
              <pre
                className="overflow-auto rounded-xl border border-slate-200 bg-white p-3 text-xs text-slate-800"
                data-testid="cadm07-workflow-message"
              >
                {workflowMsg}
              </pre>
            )}

            {activeTab === 'overview' && (
              <div className="space-y-4 rounded-2xl bg-white p-6 shadow-sm" data-testid="cadm07-overview">
                <h2 className="text-lg font-semibold text-slate-900">College Audit Overview</h2>
                <p className="text-sm text-slate-600">
                  Active capabilities are authorised by IAM keys and assignment grants. History enabled:{' '}
                  {String(Boolean(overview.historyEnabled))}.
                </p>
                <ul className="list-disc space-y-1 pl-5 text-sm text-slate-700" data-testid="cadm07-active-entries">
                  {(overview.activeEntryPoints || []).map((e) => (
                    <li key={e}>{e}</li>
                  ))}
                </ul>
                <button
                  type="button"
                  data-testid="cadm07-append-only-probe"
                  onClick={tryMutateAudit}
                  className="rounded-xl border border-red-300 bg-red-50 px-3 py-2 text-sm text-red-800"
                >
                  Probe audit mutation (append-only)
                </button>
              </div>
            )}

            {activeTab === 'search' && (
              <div className="space-y-4 rounded-2xl bg-white p-6 shadow-sm" data-testid="cadm07-search-panel">
                <h2 className="text-lg font-semibold text-slate-900">Audit Event Search</h2>
                <p className="text-sm text-slate-600">
                  Live Shared Audit college-scoped search. Unavailable sources show an error, not an empty list.
                </p>
                <button
                  type="button"
                  data-testid="cadm07-real-search"
                  onClick={loadRealAuditSearch}
                  className="rounded-xl bg-[#1F6FEB] px-4 py-2 text-sm font-medium text-white"
                >
                  Run college audit search
                </button>
                {auditMessage && (
                  <div
                    className={`rounded-xl border p-3 text-sm ${sourceStatusClass(!auditUnavailable)}`}
                    data-testid="cadm07-audit-message"
                  >
                    {auditMessage}
                  </div>
                )}
                <ul className="space-y-2" data-testid="cadm07-audit-items">
                  {auditItems.map((item) => (
                    <li key={item.eventId}>
                      <button
                        type="button"
                        className="w-full rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-left text-sm"
                        onClick={() => openAuditDetail(item.eventId)}
                      >
                        {item.action} · {item.outcome} · {item.eventTime}
                      </button>
                    </li>
                  ))}
                </ul>
                {auditDetail && (
                  <pre className="overflow-auto rounded-xl bg-slate-900 p-3 text-xs text-slate-100">
                    {JSON.stringify(auditDetail, null, 2)}
                  </pre>
                )}
              </div>
            )}

            {activeTab === 'checklist' && (
              <div className="space-y-4 rounded-2xl bg-white p-6 shadow-sm" data-testid="cadm07-checklist-panel">
                <h2 className="text-lg font-semibold text-slate-900">Published Control Checklist</h2>
                <p className="text-sm text-slate-600">
                  Read-only IADM-07 published controls applicable to this college. Withdrawn versions are excluded.
                </p>
                <button
                  type="button"
                  data-testid="cadm07-real-checklist"
                  onClick={loadRealChecklist}
                  className="rounded-xl bg-[#1F6FEB] px-4 py-2 text-sm font-medium text-white"
                >
                  Load published checklist
                </button>
                {checklistMessage && (
                  <div
                    className={`rounded-xl border p-3 text-sm ${sourceStatusClass(!checklistUnavailable)}`}
                    data-testid="cadm07-checklist-message"
                  >
                    {checklistMessage}
                  </div>
                )}
                <ul className="space-y-2" data-testid="cadm07-checklist-items">
                  {checklistItems.map((c) => (
                    <li
                      key={`${c.controlId}-${c.version}`}
                      className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-sm"
                    >
                      <div className="font-medium text-slate-900">
                        {c.code} — {c.title}
                      </div>
                      <div className="text-slate-600">
                        v{c.version} · {c.publicationStatus} · {c.mandatoryOptional || '—'} · {c.area || '—'}
                      </div>
                    </li>
                  ))}
                </ul>
              </div>
            )}

            {activeTab === 'history' && (
              <div className="space-y-4 rounded-2xl bg-white p-6 shadow-sm" data-testid="cadm07-history-panel">
                <h2 className="text-lg font-semibold text-slate-900">Compliance Activity History</h2>
                <p className="text-sm text-slate-600" data-testid="cadm07-history-enabled">
                  College-wide for R04/R31; own activity for R10/R08. R05 Principal is excluded by service policy.
                </p>
                <button
                  type="button"
                  data-testid="cadm07-history-api"
                  onClick={loadHistory}
                  className="rounded-xl bg-[#1F6FEB] px-4 py-2 text-sm font-medium text-white"
                >
                  Load activity history
                </button>
                {historyMsg && (
                  <div className="rounded-xl border border-slate-200 bg-slate-50 p-3 text-sm" data-testid="cadm07-history-message">
                    {historyMsg}
                  </div>
                )}
                <pre className="overflow-auto rounded-xl bg-slate-900 p-3 text-xs text-slate-100" data-testid="cadm07-history-items">
                  {JSON.stringify(historyItems, null, 2)}
                </pre>
              </div>
            )}

            {activeTab === 'evidence' && (
              <div className="space-y-4 rounded-2xl bg-white p-6 shadow-sm" data-testid="cadm07-evidence-panel">
                <h2 className="text-lg font-semibold text-slate-900">Evidence submission &amp; review</h2>
                <div className="grid gap-3 md:grid-cols-2">
                  <label className="text-sm">
                    Control ref
                    <input
                      className="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2"
                      value={controlRef}
                      onChange={(e) => setControlRef(e.target.value)}
                      data-testid="cadm07-evidence-control-ref"
                    />
                  </label>
                  <label className="text-sm">
                    File
                    <input
                      type="file"
                      className="mt-1 w-full text-sm"
                      onChange={(e) => onFileSelected(e.target.files?.[0] || null)}
                      data-testid="cadm07-evidence-file"
                    />
                  </label>
                </div>
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    data-testid="cadm07-evidence-submit"
                    onClick={submitEvidence}
                    className="rounded-xl bg-[#1F6FEB] px-4 py-2 text-sm font-medium text-white"
                  >
                    Submit evidence
                  </button>
                </div>
                <label className="block text-sm">
                  Reviewer/approver user id (assignment)
                  <input
                    className="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2"
                    value={reviewerUserId}
                    onChange={(e) => setReviewerUserId(e.target.value)}
                    data-testid="cadm07-grant-user-id"
                  />
                </label>
                <div className="flex flex-wrap gap-2">
                  <button type="button" data-testid="cadm07-grant-reviewer" onClick={grantReviewer} className="rounded-xl border border-slate-300 px-3 py-2 text-sm">
                    Grant reviewer
                  </button>
                  <button type="button" data-testid="cadm07-grant-approver" onClick={grantApprover} className="rounded-xl border border-slate-300 px-3 py-2 text-sm">
                    Grant approver
                  </button>
                </div>
                <label className="block text-sm">
                  Submission id
                  <input
                    className="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2"
                    value={lastSubmissionId}
                    onChange={(e) => setLastSubmissionId(e.target.value)}
                    data-testid="cadm07-submission-id"
                  />
                </label>
                <div className="flex flex-wrap gap-2">
                  <select
                    className="rounded-xl border border-slate-300 px-3 py-2 text-sm"
                    value={reviewDecision}
                    onChange={(e) => setReviewDecision(e.target.value)}
                    data-testid="cadm07-review-decision"
                  >
                    <option value="ACCEPTED">ACCEPTED</option>
                    <option value="REJECTED">REJECTED</option>
                    <option value="MORE_INFO_REQUIRED">MORE_INFO_REQUIRED</option>
                  </select>
                  <input
                    className="min-w-[240px] flex-1 rounded-xl border border-slate-300 px-3 py-2 text-sm"
                    value={reviewReason}
                    onChange={(e) => setReviewReason(e.target.value)}
                    data-testid="cadm07-review-reason"
                  />
                  <button type="button" data-testid="cadm07-evidence-review" onClick={reviewEvidence} className="rounded-xl bg-slate-800 px-4 py-2 text-sm text-white">
                    Review
                  </button>
                  <button type="button" data-testid="cadm07-evidence-approve" onClick={approveEvidence} className="rounded-xl bg-emerald-700 px-4 py-2 text-sm text-white">
                    Approve
                  </button>
                </div>
              </div>
            )}

            {activeTab === 'remediation' && (
              <div className="space-y-4 rounded-2xl bg-white p-6 shadow-sm" data-testid="cadm07-remediation-panel">
                <h2 className="text-lg font-semibold text-slate-900">Remediation tracking</h2>
                <textarea
                  className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm"
                  rows={3}
                  value={issueDescription}
                  onChange={(e) => setIssueDescription(e.target.value)}
                  data-testid="cadm07-remediation-issue"
                />
                <div className="flex flex-wrap gap-2">
                  <button type="button" data-testid="cadm07-remediation-create" onClick={createRemediation} className="rounded-xl bg-[#1F6FEB] px-4 py-2 text-sm text-white">
                    Create remediation
                  </button>
                  <input
                    className="rounded-xl border border-slate-300 px-3 py-2 text-sm"
                    value={remediationId}
                    onChange={(e) => setRemediationId(e.target.value)}
                    placeholder="remediation id"
                    data-testid="cadm07-remediation-id"
                  />
                  <button type="button" data-testid="cadm07-remediation-assign" onClick={() => transitionRemediation('ASSIGNED')} className="rounded-xl border border-slate-300 px-3 py-2 text-sm">
                    Assign
                  </button>
                  <button type="button" data-testid="cadm07-remediation-progress" onClick={() => transitionRemediation('IN_PROGRESS')} className="rounded-xl border border-slate-300 px-3 py-2 text-sm">
                    In progress
                  </button>
                  <button type="button" data-testid="cadm07-remediation-close" onClick={() => transitionRemediation('CLOSED')} className="rounded-xl bg-emerald-700 px-3 py-2 text-sm text-white">
                    Close
                  </button>
                </div>
              </div>
            )}

            {activeTab === 'notes' && (
              <div className="space-y-4 rounded-2xl bg-white p-6 shadow-sm" data-testid="cadm07-notes-panel">
                <h2 className="text-lg font-semibold text-slate-900">Investigation notes</h2>
                <label className="block text-sm">
                  Investigation ref
                  <input
                    className="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2"
                    value={investigationRef}
                    onChange={(e) => setInvestigationRef(e.target.value)}
                    data-testid="cadm07-notes-investigation-ref"
                  />
                </label>
                <textarea
                  className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm"
                  rows={4}
                  value={noteBody}
                  onChange={(e) => setNoteBody(e.target.value)}
                  data-testid="cadm07-notes-body"
                />
                <button type="button" data-testid="cadm07-notes-create" onClick={createNote} className="rounded-xl bg-[#1F6FEB] px-4 py-2 text-sm text-white">
                  Create note
                </button>
              </div>
            )}

            {activeTab === 'export' && (
              <div className="space-y-4 rounded-2xl bg-white p-6 shadow-sm" data-testid="cadm07-export-panel">
                <h2 className="text-lg font-semibold text-slate-900">Download &amp; ZIP export</h2>
                <p className="text-sm text-slate-600">
                  Individual download and bulk ZIP are enforced by CADM-07 + STM-06. HOD export requires trusted
                  department scope from CADM-04 (never a client department claim).
                </p>
                <label className="block text-sm">
                  Submission id
                  <input
                    className="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2"
                    value={lastSubmissionId}
                    onChange={(e) => setLastSubmissionId(e.target.value)}
                    data-testid="cadm07-export-submission-id"
                  />
                </label>
                <div className="flex flex-wrap gap-2">
                  <button type="button" data-testid="cadm07-evidence-download" onClick={downloadEvidence} className="rounded-xl bg-[#1F6FEB] px-4 py-2 text-sm text-white">
                    Download evidence
                  </button>
                  <button type="button" data-testid="cadm07-evidence-export" onClick={exportZip} className="rounded-xl bg-slate-800 px-4 py-2 text-sm text-white">
                    Export ZIP
                  </button>
                </div>
              </div>
            )}

            {activeTab === 'synthetic' && overview.syntheticFixtureEnabled && (
              <div className="space-y-4 rounded-2xl bg-white p-6 shadow-sm" data-testid="cadm07-synthetic-panel">
                <div
                  className="rounded-xl border border-amber-300 bg-amber-50 p-3 text-sm text-amber-900"
                  data-testid="cadm07-fixture-banner"
                >
                  {overview.fixtureBanner || 'TEST FIXTURE - SYNTHETIC DATA'}
                </div>
                <p className="text-sm text-slate-600">
                  Synthetic paths are verification-only and never mixed into live search/checklist results.
                </p>
                <select
                  className="rounded-xl border border-slate-300 px-3 py-2 text-sm"
                  value={scenario}
                  onChange={(e) => setScenario(e.target.value as typeof scenario)}
                  data-testid="cadm07-scenario"
                >
                  <option value="success">success</option>
                  <option value="empty">empty</option>
                  <option value="unavailable">unavailable</option>
                </select>
                <div className="flex flex-wrap gap-2">
                  <button type="button" data-testid="cadm07-synthetic-search" onClick={runSyntheticAuditSearch} className="rounded-xl border border-slate-300 px-3 py-2 text-sm">
                    Synthetic audit search
                  </button>
                  <button type="button" data-testid="cadm07-synthetic-checklist" onClick={runSyntheticChecklist} className="rounded-xl border border-slate-300 px-3 py-2 text-sm">
                    Synthetic checklist
                  </button>
                </div>
              </div>
            )}
          </>
        )}
      </div>
    </div>
  );
}
