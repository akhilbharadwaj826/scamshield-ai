import { useEffect, useRef, useState } from 'react';
import { ApiError, downloadEvidencePdf, getEvidenceReport } from '../api/scamshieldApi';
import type { ComplaintStatus } from '../types/scamshield';
import { buildMailtoLink } from '../utils/mailto';

interface EvidenceActionsProps {
  complaintId: string;
  status: ComplaintStatus | null;
}

function evidenceError(error: unknown): string {
  if (error instanceof ApiError) {
    switch (error.status) {
      case 409: return 'Confirm the complaint before exporting evidence.';
      case 404: return 'Evidence was not found or is unavailable.';
      case 500: return 'The server could not generate the evidence. Please try again.';
      default: return `Evidence request failed (${error.status}). Please try again.`;
    }
  }
  return 'Could not access evidence. Check your connection and try again.';
}

export default function EvidenceActions({ complaintId, status }: EvidenceActionsProps) {
  const [loading, setLoading] = useState<'pdf' | 'email' | null>(null);
  const [error, setError] = useState<string | null>(null);
  const request = useRef<AbortController | null>(null);

  useEffect(() => () => request.current?.abort(), [complaintId, status]);

  async function run(action: 'pdf' | 'email') {
    if (status !== 'CONFIRMED' || request.current) return;
    const controller = new AbortController();
    request.current = controller;
    setLoading(action);
    setError(null);
    try {
      if (action === 'pdf') {
        const blob = await downloadEvidencePdf(complaintId, controller.signal);
        if (controller.signal.aborted) return;
        const url = URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        try {
          anchor.href = url;
          anchor.download = `scamshield-evidence-${complaintId}.pdf`;
          document.body.appendChild(anchor);
          anchor.click();
        } finally {
          anchor.remove();
          // Give the browser time to begin the download.
          window.setTimeout(() => URL.revokeObjectURL(url), 1000);
        }
      } else {
        const report = await getEvidenceReport(complaintId, controller.signal);
        if (controller.signal.aborted) return;
        window.location.href = buildMailtoLink(report);
      }
    } catch (err) {
      if (!controller.signal.aborted) setError(evidenceError(err));
    } finally {
      if (request.current === controller) request.current = null;
      if (!controller.signal.aborted) setLoading(null);
    }
  }

  if (status !== 'CONFIRMED') return null;

  return (
    <div className="space-y-2">
      <div className="flex flex-wrap gap-2">
        <button type="button" disabled={loading !== null} onClick={() => run('pdf')}
          className="rounded-lg bg-emerald-600 px-4 py-2 text-sm font-medium hover:bg-emerald-500 disabled:opacity-50">
          {loading === 'pdf' ? 'Downloading...' : 'Download Evidence PDF'}
        </button>
        <button type="button" disabled={loading !== null} onClick={() => run('email')}
          className="rounded-lg bg-slate-800 px-4 py-2 text-sm font-medium hover:bg-slate-700 disabled:opacity-50">
          {loading === 'email' ? 'Preparing email...' : 'Auto-Fill Draft Email'}
        </button>
      </div>
      <p className="text-xs text-slate-400">
        Note: Download the PDF first and attach it manually to the drafted email.
      </p>
      {error && <p role="alert" className="text-sm text-rose-300">{error}</p>}
    </div>
  );
}
