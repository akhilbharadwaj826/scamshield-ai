export type ComplaintStatus = 'PENDING_CONFIRMATION' | 'CONFIRMED' | 'DISMISSED' | 'EXPIRED';

export interface AnalyzeRequest {
  message: string;
}

export interface ExtractedIndicator {
  type: string;
  value: string;
  reportedCount?: number;
}

export interface AnalyzeResponse {
  riskScore: number;
  riskLevel: string;
  scamCategory: string;
  redactedMessage: string;
  redFlags: string[];
  recommendedActions: string[];
  extractedIndicators: ExtractedIndicator[];
  complaintDraftId: string | null;
  complaintStatus: ComplaintStatus | null;
  draftComplaintBody: string;
  cached: boolean;
}

export interface ComplaintActionResponse {
  id: string;
  status: ComplaintStatus;
  complaintStatus?: ComplaintStatus;
}

export interface EvidenceReport {
  complaintId: string;
  incidentTimestamp: string | null;
  riskScore: number;
  riskLevel: string;
  scamCategory: string;
  redactedMessage: string;
  extractedIndicators: ExtractedIndicator[];
  enrichmentFindings: string[];
  finalComplaintText: string;
}
