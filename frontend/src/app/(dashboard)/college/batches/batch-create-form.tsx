'use client';

import React, { useState } from 'react';
import { useRouter } from 'next/navigation';
import { Plus, Layers } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Card, CardHeader, CardTitle, CardDescription, CardContent } from '@/components/ui/card';

interface ProgramOption {
  id: string;
  code?: string;
  name?: string;
}

interface Props {
  programs: ProgramOption[];
}

export function BatchCreateForm({ programs }: Props) {
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const [batchCode, setBatchCode] = useState('');
  const [name, setName] = useState('');
  const [courseId, setCourseId] = useState(programs[0]?.id || '');
  const [capacity, setCapacity] = useState('60');
  const [semesterNo, setSemesterNo] = useState('1');
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsLoading(true);
    setError(null);
    setSuccess(null);
    try {
      const res = await fetch('/api/college/batches', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          batchCode: batchCode.trim(),
          name: name.trim(),
          courseId,
          capacity: Number(capacity) || 0,
          semesterNo: Number(semesterNo) || 1,
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(
          data.detail ||
            data.error?.detail ||
            data.error?.message ||
            data.message ||
            data.title ||
            `Batch create failed (HTTP ${res.status})`
        );
        return;
      }
      const created = data.data || data;
      setSuccess(
        `Created batch ${created.batchCode || created.code || batchCode} (${created.id || 'persisted'}).`
      );
      setBatchCode('');
      setName('');
      router.refresh();
    } catch (err: any) {
      setError(err?.message || 'Network error creating batch');
    } finally {
      setIsLoading(false);
    }
  };

  if (programs.length === 0) {
    return (
      <div
        className="rounded-md border border-amber-300 bg-amber-50 p-3 text-xs text-amber-900"
        data-testid="college-batches-create-no-programs"
      >
        No academic programs available to attach a new batch. Resolve program catalogue first.
      </div>
    );
  }

  return (
    <Card data-testid="college-batches-create-card">
      <CardHeader className="flex flex-row items-center justify-between gap-3">
        <div>
          <CardTitle>Create Academic Batch</CardTitle>
          <CardDescription>
            Persists to PostgreSQL via Gateway → ACD-04 (`acd.batches`). Matrix ACD-07 Manage/Write.
          </CardDescription>
        </div>
        <Button
          type="button"
          variant={open ? 'outline' : 'primary'}
          size="sm"
          onClick={() => setOpen(!open)}
          data-testid="college-batches-create-toggle"
        >
          <Plus className="mr-1.5 h-4 w-4" />
          {open ? 'Close' : 'New Batch'}
        </Button>
      </CardHeader>
      {open && (
        <CardContent>
          <form onSubmit={handleSubmit} className="space-y-3 text-xs" data-testid="college-batches-create-form">
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              <label className="space-y-1">
                <span className="font-semibold text-cx-ink">Batch code</span>
                <Input
                  value={batchCode}
                  onChange={(e) => setBatchCode(e.target.value)}
                  placeholder="CSE-2026-A"
                  required
                  data-testid="college-batches-create-code"
                />
              </label>
              <label className="space-y-1">
                <span className="font-semibold text-cx-ink">Display name</span>
                <Input
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="B.Tech CSE 2026 Section A"
                  required
                  data-testid="college-batches-create-name"
                />
              </label>
              <label className="space-y-1 sm:col-span-2">
                <span className="font-semibold text-cx-ink">Program</span>
                <select
                  className="w-full rounded-md border border-cx-line bg-white px-3 py-2"
                  value={courseId}
                  onChange={(e) => setCourseId(e.target.value)}
                  required
                  data-testid="college-batches-create-program"
                >
                  {programs.map((p) => (
                    <option key={p.id} value={p.id}>
                      {(p.code || 'PROG') + ' — ' + (p.name || p.id)}
                    </option>
                  ))}
                </select>
              </label>
              <label className="space-y-1">
                <span className="font-semibold text-cx-ink">Capacity</span>
                <Input
                  type="number"
                  min={0}
                  value={capacity}
                  onChange={(e) => setCapacity(e.target.value)}
                  data-testid="college-batches-create-capacity"
                />
              </label>
              <label className="space-y-1">
                <span className="font-semibold text-cx-ink">Term / semester no</span>
                <Input
                  type="number"
                  min={0}
                  value={semesterNo}
                  onChange={(e) => setSemesterNo(e.target.value)}
                  data-testid="college-batches-create-semester"
                />
              </label>
            </div>
            {error && (
              <div className="rounded-md border border-red-300 bg-red-50 p-2 text-red-800" data-testid="college-batches-create-error">
                {error}
              </div>
            )}
            {success && (
              <div
                className="rounded-md border border-emerald-300 bg-emerald-50 p-2 text-emerald-900 flex items-center gap-2"
                data-testid="college-batches-create-success"
              >
                <Layers className="h-4 w-4" />
                {success}
              </div>
            )}
            <Button type="submit" variant="primary" size="sm" disabled={isLoading} data-testid="college-batches-create-submit">
              {isLoading ? 'Creating…' : 'Create batch'}
            </Button>
          </form>
        </CardContent>
      )}
    </Card>
  );
}
