package com.scamshield.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EvidenceReport(
        UUID complaintId,
        Instant incidentTimestamp,
        int riskScore,
        String riskLevel,
        String scamCategory,
        String redactedMessage,
        List<ExtractedIndicatorDto> extractedIndicators,
        List<String> enrichmentFindings,
        String finalComplaintText
) {
}
