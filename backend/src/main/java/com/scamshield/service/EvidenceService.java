package com.scamshield.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scamshield.config.ScamShieldFeatureProperties;
import com.scamshield.dto.EvidenceReport;
import com.scamshield.exception.ResourceNotFoundException;
import com.scamshield.model.ComplaintDraft;
import com.scamshield.model.ComplaintStatus;
import com.scamshield.repository.ComplaintDraftRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class EvidenceService {
    private final ComplaintDraftRepository repository;
    private final ScamShieldFeatureProperties features;
    private final ObjectMapper mapper;

    public EvidenceService(ComplaintDraftRepository repository, ScamShieldFeatureProperties features,
                           ObjectMapper mapper) {
        this.repository = repository;
        this.features = features;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public EvidenceReport getReport(UUID id) {
        if (!features.evidence()) {
            throw new ResourceNotFoundException("Evidence is unavailable");
        }
        ComplaintDraft draft = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Complaint draft not found: " + id));
        if (draft.getStatus() != ComplaintStatus.CONFIRMED) {
            throw new IllegalStateException("Evidence requires a confirmed complaint");
        }

        // Older rows have only the summary and creation timestamp, and no indicator snapshot.
        String message = draft.getEvidenceRedactedMessage() != null
                ? draft.getEvidenceRedactedMessage() : draft.getRedactedSummary();
        String level = draft.getRiskLevel() != null ? draft.getRiskLevel() : riskLevel(draft.getRiskScore());
        return new EvidenceReport(
                draft.getId(),
                draft.getIncidentTimestamp() != null ? draft.getIncidentTimestamp() : draft.getCreatedAt(),
                draft.getRiskScore(), EvidencePrivacy.redact(level),
                EvidencePrivacy.redact(draft.getScamCategory()), EvidencePrivacy.redact(message),
                EvidenceSnapshotCodec.decode(mapper, draft.getEvidenceIndicatorsJson()),
                List.of(), EvidencePrivacy.redact(draft.getDraftBody()));
    }

    private String riskLevel(int score) {
        return score >= 70 ? "HIGH" : score >= 40 ? "MEDIUM" : "LOW";
    }
}
