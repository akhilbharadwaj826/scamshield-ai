import type { ExtractedIndicator } from '../types/scamshield';

export interface EvidenceDraftInput {
  complaintId: string;
  incidentTimestamp: string | null;
  riskScore: number;
  riskLevel: string;
  scamCategory: string;
  redactedMessage: string;
  extractedIndicators: ExtractedIndicator[];
  finalComplaintText: string;
}

const MAX_URL_LENGTH = 1800;
const TRUNCATED = '... [truncated - see attached PDF]';

function safeText(value: string, limit: number): string {
  // Avoid splitting surrogate pairs or passing lone surrogates to encodeURIComponent.
  return Array.from(value.slice(0, limit + 1))
    .slice(0, limit)
    .join('')
    .replace(/[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(?<![\uD800-\uDBFF])[\uDC00-\uDFFF]/g, '?');
}

function encodeLines(text: string): string {
  return encodeURIComponent(text.replace(/\r\n|\r|\n/g, '\r\n'));
}

function label(value: string, limit: number): string {
  return value.slice(0, limit).replace(/[^a-zA-Z0-9_-]/g, '_');
}

export function buildMailtoLink(evidence: EvidenceDraftInput): string {
  const subject = 'ScamShield evidence report';
  const id = /^[a-f0-9-]{1,36}$/i.test(evidence.complaintId) ? evidence.complaintId : 'Unavailable';
  const timestamp = evidence.incidentTimestamp && /^[0-9T:.+Z-]{1,40}$/.test(evidence.incidentTimestamp)
    ? evidence.incidentTimestamp : 'Not recorded';
  const prefix = `Complaint ID: ${id}
Incident timestamp: ${timestamp}
Risk: ${evidence.riskScore} (${label(evidence.riskLevel, 24)})
Category: ${label(evidence.scamCategory, 80)}`;
  // Indicator values may contain personal identifiers. Include their types and counts only.
  const indicators = evidence.extractedIndicators.slice(0, 12)
    .map((item) => `${label(item.type, 24)} (${item.reportedCount ?? 1})`).join(', ') || 'None recorded';
  const message = Array.from(safeText(evidence.redactedMessage, 12000));
  const complaint = Array.from(safeText(evidence.finalComplaintText, 12000));
  const capped = evidence.redactedMessage.length > 12000 || evidence.finalComplaintText.length > 12000
    || evidence.extractedIndicators.length > 12;

  function link(limit: number, truncated: boolean): string {
    const body = [
      prefix,
      `Redacted message:\n${message.slice(0, limit).join('')}`,
      `Extracted indicators: ${indicators}`,
      `Confirmed complaint:\n${complaint.slice(0, limit).join('')}`,
      ...(truncated ? [TRUNCATED] : []),
      'Please attach the downloaded evidence PDF manually before sending this email.',
    ].join('\n\n');
    return `mailto:?subject=${encodeURIComponent(subject)}&body=${encodeLines(body)}`;
  }

  const full = link(Math.max(message.length, complaint.length), capped);
  if (full.length <= MAX_URL_LENGTH) return full;
  let low = 0;
  let high = Math.max(message.length, complaint.length);
  while (low < high) {
    const mid = Math.ceil((low + high) / 2);
    if (link(mid, true).length <= MAX_URL_LENGTH) low = mid;
    else high = mid - 1;
  }
  return link(low, true);
}
