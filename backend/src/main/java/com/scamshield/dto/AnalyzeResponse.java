package com.scamshield.dto;

import com.scamshield.model.ComplaintStatus;

import java.util.List;
import java.util.UUID;

public record AnalyzeResponse(int riskScore,
                              String riskLevel,
                              String scamCategory,
                              String redactedMessage,
                              List<String> redFlags,
                              List<String> recommendedActions,
                              List<ExtractedIndicatorDto> extractedIndicators,
                              UUID complaintDraftId,
                              ComplaintStatus complaintStatus,
                              String draftComplaintBody,
                              boolean cached) {
}