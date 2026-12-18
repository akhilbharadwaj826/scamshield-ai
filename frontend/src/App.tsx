import { useState } from 'react';
import {
  ShieldAlert,
  CheckCircle2,
  XCircle,
  Copy,
  Check,
  Database,
  Send,
  Home,
} from 'lucide-react';
import {
  analyzeMessage,
  confirmComplaint,
  dismissComplaint,
  ApiError,
} from './api/scamshieldApi';
import type { AnalyzeResponse, ComplaintStatus } from './types/scamshield';
import EvidenceActions from './components/EvidenceActions';

export default function App() {
  const [message, setMessage] = useState('');
  const [result, setResult] = useState<AnalyzeResponse | null>(null);
  const [loadingAnalyze, setLoadingAnalyze] = useState(false);
  const [actionLoading, setActionLoading] = useState<'confirm' | 'dismiss' | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  async function handleAnalyze(e: React.FormEvent) {
    e.preventDefault();
    if (!message.trim()) return;

    setLoadingAnalyze(true);
    setError(null);
    setStatusMessage(null);
    setCopied(false);

    try {
      const data = await analyzeMessage({ message: message.trim() });
      setResult(data);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to analyze message');
    } finally {
      setLoadingAnalyze(false);
    }
  }

  async function handleAction(action: 'confirm' | 'dismiss') {
    if (!result?.complaintDraftId) return;

    setActionLoading(action);
    setError(null);
    setStatusMessage(null);

    try {
      const updated =
        action === 'confirm'
          ? await confirmComplaint(result.complaintDraftId)
          : await dismissComplaint(result.complaintDraftId);

      const nextStatus: ComplaintStatus | undefined = updated.status ?? updated.complaintStatus;
      if (!nextStatus) throw new Error('The server did not return a complaint status.');

      setResult((prev) =>
        prev ? { ...prev, complaintStatus: nextStatus } : prev
      );

      setStatusMessage(
        nextStatus === 'CONFIRMED'
          ? 'Complaint confirmed successfully. You can copy the draft and submit it on cybercrime.gov.in or call 1930.'
          : 'Complaint draft dismissed successfully.'
      );
    } catch (err) {
      if (err instanceof ApiError && err.status === 409) {
        setError('This complaint draft is already finalized and cannot change state.');
      } else {
        setError(err instanceof Error ? err.message : 'Action failed');
      }
    } finally {
      setActionLoading(null);
    }
  }

  async function handleCopyDraft() {
    if (!result?.draftComplaintBody) return;
    await navigator.clipboard.writeText(result.draftComplaintBody);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  }

  function handleReturnHome() {
    setMessage('');
    setResult(null);
    setError(null);
    setStatusMessage(null);
    setCopied(false);
  }

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 p-6">
      <div className="max-w-4xl mx-auto space-y-6">
        <header className="flex items-center justify-between border-b border-slate-800 pb-4">
          <div className="flex items-center gap-3">
            <ShieldAlert className="w-7 h-7 text-rose-400" />
            <div>
              <h1 className="text-xl font-bold tracking-tight">ScamShield AI</h1>
              <p className="text-xs text-slate-400">
                Suspicious Message Analyzer &amp; Cybercrime Complaint Assistant
              </p>
            </div>
          </div>
          <span className="text-xs text-slate-400">Helpline: 1930 | cybercrime.gov.in</span>
        </header>

        <form
          onSubmit={handleAnalyze}
          className="bg-slate-900 border border-slate-800 rounded-xl p-4 space-y-3"
        >
          <textarea
            rows={4}
            value={message}
            onChange={(e) => setMessage(e.target.value)}
            placeholder="Paste a suspicious SMS, WhatsApp message, or email to check for scam risk..."
            className="w-full rounded-lg bg-slate-950 border border-slate-700 p-3 text-sm text-slate-100 focus:outline-none focus:border-sky-500"
          />

          <div className="flex items-center justify-between">
            <span className="text-xs text-slate-400">
              Sensitive identifiers are masked before analysis; high-risk messages generate a complaint draft.
            </span>
            <button
              type="submit"
              disabled={loadingAnalyze || !message.trim()}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-sky-600 hover:bg-sky-500 disabled:opacity-50 text-sm font-medium transition"
            >
              <Send className="w-4 h-4" />
              {loadingAnalyze ? 'Analyzing...' : 'Analyze Message'}
            </button>
          </div>
        </form>

        {error && (
          <div className="rounded-xl border border-rose-500/40 bg-rose-950/40 p-3 text-sm text-rose-200">
            {error}
          </div>
        )}

        {statusMessage && (
          <div className="rounded-xl border border-emerald-500/40 bg-emerald-950/40 p-3 text-sm text-emerald-200">
            {statusMessage}
          </div>
        )}

        {result && (
          <section className="bg-slate-900 border border-slate-800 rounded-xl p-5 space-y-5">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <span className="text-xs uppercase tracking-wider text-slate-400">
                  Category: <strong className="text-slate-200">{result.scamCategory}</strong>
                </span>
                <h2 className="text-lg font-semibold mt-0.5">
                  Risk Score: {result.riskScore} ({result.riskLevel})
                </h2>
              </div>

              <span
                className={`inline-flex items-center gap-1.5 text-xs px-2.5 py-1 rounded-full border ${
                  result.cached
                    ? 'bg-emerald-950/60 border-emerald-700/50 text-emerald-300'
                    : 'bg-slate-800 border-slate-700 text-slate-300'
                }`}
              >
                <Database className="w-3.5 h-3.5" />
                {result.cached ? 'Cached (Redis)' : 'Fresh Analysis'}
              </span>
            </div>

            <div className="grid md:grid-cols-3 gap-4 text-sm">
              <div className="bg-slate-950/70 border border-slate-800 rounded-lg p-3">
                <h3 className="font-medium text-rose-300 mb-2">Red Flags</h3>
                <ul className="list-disc list-inside space-y-1 text-slate-300">
                  {result.redFlags?.length ? (
                    result.redFlags.map((item, i) => <li key={i}>{item}</li>)
                  ) : (
                    <li className="text-slate-500">None listed</li>
                  )}
                </ul>
              </div>

              <div className="bg-slate-950/70 border border-slate-800 rounded-lg p-3">
                <h3 className="font-medium text-sky-300 mb-2">Recommended Actions</h3>
                <ul className="list-disc list-inside space-y-1 text-slate-300">
                  {result.recommendedActions?.length ? (
                    result.recommendedActions.map((item, i) => <li key={i}>{item}</li>)
                  ) : (
                    <li className="text-slate-500">None listed</li>
                  )}
                </ul>
              </div>

              <div className="bg-slate-950/70 border border-slate-800 rounded-lg p-3">
                <h3 className="font-medium text-amber-300 mb-2">Extracted Indicators</h3>
                <ul className="space-y-1.5 text-slate-300">
                  {result.extractedIndicators?.length ? (
                    result.extractedIndicators.map((item, i) => (
                      <li
                        key={`${item.type}-${item.value}-${i}`}
                        className="text-xs bg-slate-900 border border-slate-800 rounded px-2.5 py-1.5"
                      >
                        <span className="font-semibold text-amber-200">{item.type}:</span>{' '}
                        <span className="font-mono text-slate-100">{item.value}</span>
                        {typeof item.reportedCount === 'number' && (
                          <span className="ml-2 text-slate-400">
                            (reported: {item.reportedCount})
                          </span>
                        )}
                      </li>
                    ))
                  ) : (
                    <li className="text-slate-500">None extracted</li>
                  )}
                </ul>
              </div>
            </div>

            {result.complaintDraftId && (
              <div className="border-t border-slate-800 pt-4 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <h3 className="font-semibold">Complaint Draft</h3>
                    <span className="text-xs px-2.5 py-0.5 rounded-full bg-slate-800 border border-slate-700 text-slate-200">
                      {result.complaintStatus ?? 'PENDING_CONFIRMATION'}
                    </span>
                  </div>

                  <button
                    type="button"
                    onClick={handleCopyDraft}
                    className="inline-flex items-center gap-1.5 text-xs px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-200"
                  >
                    {copied ? (
                      <Check className="w-3.5 h-3.5 text-emerald-400" />
                    ) : (
                      <Copy className="w-3.5 h-3.5" />
                    )}
                    {copied ? 'Copied' : 'Copy Draft'}
                  </button>
                </div>

                <pre className="whitespace-pre-wrap rounded-lg bg-slate-950 border border-slate-800 p-3 text-xs text-slate-300 font-sans">
                  {result.draftComplaintBody}
                </pre>

                {result.complaintStatus === 'PENDING_CONFIRMATION' ? (
                  <div className="flex items-center gap-3">
                    <button
                      type="button"
                      disabled={actionLoading !== null}
                      onClick={() => handleAction('confirm')}
                      className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-500 disabled:opacity-40 disabled:cursor-not-allowed text-sm font-medium transition"
                    >
                      <CheckCircle2 className="w-4 h-4" />
                      {actionLoading === 'confirm' ? 'Confirming...' : 'Confirm Complaint'}
                    </button>

                    <button
                      type="button"
                      disabled={actionLoading !== null}
                      onClick={() => handleAction('dismiss')}
                      className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-slate-800 hover:bg-slate-700 disabled:opacity-40 disabled:cursor-not-allowed text-sm font-medium transition"
                    >
                      <XCircle className="w-4 h-4" />
                      {actionLoading === 'dismiss' ? 'Dismissing...' : 'Dismiss Draft'}
                    </button>
                  </div>
                ) : (
                  <div className="space-y-3">
                    <EvidenceActions
                      key={result.complaintDraftId}
                      complaintId={result.complaintDraftId}
                      status={result.complaintStatus}
                    />
                    <button
                      type="button"
                      onClick={handleReturnHome}
                      className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-sky-600 hover:bg-sky-500 text-sm font-medium transition"
                    >
                      <Home className="w-4 h-4" />
                      Return to Home
                    </button>
                  </div>
                )}
              </div>
            )}
          </section>
        )}
      </div>
    </div>
  );
}
