'use client';

import { useState } from 'react';
import { AlertTriangle, CheckCircle2, Lock, Search, UserPlus } from 'lucide-react';

export interface HrmEmployeeItem {
  id: string;
  employeeNo: string;
  displayName: string;
  status: string;
  departmentName?: string;
  designationName?: string;
  employmentType?: string;
  officialEmail?: string;
}

interface Props {
  initialState: 'loaded' | 'empty' | 'access-denied' | 'service-unavailable';
  initialItems: HrmEmployeeItem[];
  canWrite: boolean;
  roleLabel: string;
  errorMessage?: string;
}

export function HrmDeskClient({ initialState, initialItems, canWrite, roleLabel, errorMessage }: Props) {
  const [state, setState] = useState<'loaded' | 'empty' | 'access-denied' | 'validation-error' | 'service-unavailable'>(initialState);
  const [items, setItems] = useState<HrmEmployeeItem[]>(initialItems);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [banner, setBanner] = useState<string | null>(errorMessage || null);
  const [showCreate, setShowCreate] = useState(false);
  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [officialEmail, setOfficialEmail] = useState('');

  async function handleSearch() {
    setBanner(null);
    try {
      const qs = new URLSearchParams({ endpoint: canWrite ? 'employees' : 'directory', limit: '50' });
      if (query.trim()) qs.set('q', query.trim());
      if (statusFilter) qs.set('status', statusFilter);
      const res = await fetch(`/api/college/hrm?${qs.toString()}`, { cache: 'no-store' });
      if (res.status === 403 || res.status === 401) {
        setState('access-denied');
        return;
      }
      if (!res.ok) {
        setState('service-unavailable');
        return;
      }
      const data = await res.json();
      const next = (data.items || []).map((e: any) => ({
        id: e.id || e.employeeId,
        employeeNo: e.employeeNo,
        displayName: e.displayName,
        status: e.status,
        departmentName: e.departmentName,
        designationName: e.designationName,
        employmentType: e.employmentType,
        officialEmail: e.officialEmail,
      }));
      setItems(next);
      setState(next.length > 0 ? 'loaded' : 'empty');
    } catch {
      setState('service-unavailable');
    }
  }

  async function handleCreate(e: React.FormEvent) {
    e.preventDefault();
    setBanner(null);
    if (!firstName.trim()) {
      setState('validation-error');
      setBanner('First name is required.');
      return;
    }
    const res = await fetch('/api/college/hrm', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ firstName, lastName, officialEmail }),
    });
    const body = await res.json().catch(() => ({}));
    if (!res.ok) {
      setState(res.status === 403 ? 'access-denied' : res.status === 422 || res.status === 400 ? 'validation-error' : 'service-unavailable');
      setBanner(body.detail || 'Unable to create employee.');
      return;
    }
    setShowCreate(false);
    setFirstName('');
    setLastName('');
    setOfficialEmail('');
    await handleSearch();
  }

  return (
    <div className="space-y-5" data-testid="hrm01-desk-root">
      <div className="flex flex-wrap items-center justify-between gap-3 bg-white border border-[#CBD5E1] rounded p-4">
        <div className="flex items-center gap-2 text-xs text-[#475569]">
          <span className="px-2 py-0.5 rounded bg-[#EFF6FF] text-[#1F6FEB] font-semibold">{roleLabel}</span>
          {!canWrite && (
            <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded bg-[#F1F5F9] text-[#334155]">
              <Lock className="w-3 h-3" /> Read-Only T1/T2 Scope
            </span>
          )}
        </div>
        <div className="flex items-center gap-2">
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search by name or employeeNo..."
            className="px-3 py-1.5 text-sm border border-[#CBD5E1] rounded bg-[#F8FAFC]"
          />
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            className="px-2.5 py-1.5 text-sm border border-[#CBD5E1] rounded bg-[#F8FAFC]"
          >
            <option value="">All Statuses</option>
            <option value="ACTIVE">ACTIVE</option>
            <option value="PROBATION">PROBATION</option>
            <option value="ON_LEAVE">ON_LEAVE</option>
            <option value="EXITED">EXITED</option>
          </select>
          <button
            type="button"
            onClick={handleSearch}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-sm font-medium text-white bg-[#1F6FEB] rounded"
          >
            <Search className="w-4 h-4" /> Search
          </button>
          {canWrite && (
            <button
              type="button"
              onClick={() => setShowCreate(!showCreate)}
              data-testid="hrm01-add-btn"
              className="inline-flex items-center gap-1.5 px-3 py-1.5 text-sm font-medium text-white bg-[#0F172A] rounded"
            >
              <UserPlus className="w-4 h-4" /> New Employee
            </button>
          )}
        </div>
      </div>

      {state === 'access-denied' && (
        <div data-testid="hrm01-state-denied" className="bg-[#FEF2F2] border border-[#EF4444] text-[#991B1B] rounded p-4 text-sm">
          Access Denied: Your role does not have permission to view this HRM-01 resource.
        </div>
      )}

      {state === 'service-unavailable' && (
        <div data-testid="hrm01-state-unavailable" className="bg-[#FEF3C7] border border-[#F59E0B] text-[#92400E] rounded p-4 flex items-center gap-2 text-sm">
          <AlertTriangle className="w-4 h-4" /> HRM-01 Employee Information Service is currently unavailable.
        </div>
      )}

      {state === 'validation-error' && banner && (
        <div data-testid="hrm01-state-validation" className="bg-[#FEF2F2] border border-[#F87171] text-[#991B1B] rounded p-3 text-sm">
          {banner}
        </div>
      )}

      {showCreate && canWrite && (
        <form onSubmit={handleCreate} className="bg-white border border-[#CBD5E1] rounded p-4 grid grid-cols-1 md:grid-cols-4 gap-3">
          <input value={firstName} onChange={(e) => setFirstName(e.target.value)} placeholder="First name *" className="px-3 py-1.5 text-sm border rounded" />
          <input value={lastName} onChange={(e) => setLastName(e.target.value)} placeholder="Last name" className="px-3 py-1.5 text-sm border rounded" />
          <input value={officialEmail} onChange={(e) => setOfficialEmail(e.target.value)} placeholder="Official email" className="px-3 py-1.5 text-sm border rounded" />
          <button type="submit" className="px-3 py-1.5 text-sm font-medium text-white bg-[#1F6FEB] rounded">Create Master</button>
        </form>
      )}

      {state === 'empty' && (
        <div data-testid="hrm01-state-empty" className="bg-white border border-[#CBD5E1] rounded p-8 text-center text-sm text-[#64748B]">
          No employee records matched your institutional scope and filters.
        </div>
      )}

      {state === 'loaded' && (
        <div data-testid="hrm01-state-loaded" className="bg-white border border-[#CBD5E1] rounded overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-[#F8FAFC] border-b border-[#CBD5E1] text-xs uppercase text-[#475569]">
              <tr>
                <th className="px-4 py-3">Employee No</th>
                <th className="px-4 py-3">Name</th>
                <th className="px-4 py-3">Department</th>
                <th className="px-4 py-3">Official Email (T2)</th>
                <th className="px-4 py-3">Status</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#E2E8F0]">
              {items.map((emp) => (
                <tr key={emp.id} className="hover:bg-[#F8FAFC]">
                  <td className="px-4 py-3 font-mono text-xs text-[#0F172A]">{emp.employeeNo}</td>
                  <td className="px-4 py-3 font-medium text-[#0F172A]">{emp.displayName}</td>
                  <td className="px-4 py-3 text-[#475569]">{emp.departmentName || '—'}</td>
                  <td className="px-4 py-3 text-[#475569]">{emp.officialEmail || '—'}</td>
                  <td className="px-4 py-3">
                    <span className="inline-flex items-center gap-1 px-2 py-0.5 text-xs rounded bg-[#ECFDF5] text-[#065F46]">
                      <CheckCircle2 className="w-3 h-3" /> {emp.status}
                    </span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
