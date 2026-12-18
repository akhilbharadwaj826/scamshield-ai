import type {
  AnalyzeRequest,
  AnalyzeResponse,
  ComplaintActionResponse,
  EvidenceReport,
} from '../types/scamshield';

export class ApiError extends Error {
  status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

async function parseJsonOrThrow<T>(response: Response): Promise<T> {
  const data = await response.json().catch(() => null);
  if (!response.ok) {
    const message =
      (data && typeof data.message === 'string' && data.message) ||
      `Request failed with status ${response.status}`;
    throw new ApiError(message, response.status);
  }
  return data as T;
}

export async function analyzeMessage(payload: AnalyzeRequest): Promise<AnalyzeResponse> {
  const response = await fetch('/api/v1/analyze', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  return parseJsonOrThrow<AnalyzeResponse>(response);
}

export async function confirmComplaint(draftId: string): Promise<ComplaintActionResponse> {
  const response = await fetch(`/api/v1/complaints/${draftId}/confirm`, {
    method: 'POST',
  });
  return parseJsonOrThrow<ComplaintActionResponse>(response);
}

export async function dismissComplaint(draftId: string): Promise<ComplaintActionResponse> {
  const response = await fetch(`/api/v1/complaints/${draftId}/dismiss`, {
    method: 'POST',
  });
  return parseJsonOrThrow<ComplaintActionResponse>(response);
}

export async function getEvidenceReport(id: string, signal?: AbortSignal): Promise<EvidenceReport> {
  const response = await fetch(`/api/v1/complaints/${encodeURIComponent(id)}/evidence`, { signal });
  return parseJsonOrThrow<EvidenceReport>(response);
}

export async function downloadEvidencePdf(id: string, signal?: AbortSignal): Promise<Blob> {
  const response = await fetch(`/api/v1/complaints/${encodeURIComponent(id)}/evidence.pdf`, { signal });
  if (!response.ok) {
    throw new ApiError(`Evidence download failed (${response.status})`, response.status);
  }
  return response.blob();
}
