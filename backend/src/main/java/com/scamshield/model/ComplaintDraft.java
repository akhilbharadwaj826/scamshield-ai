package com.scamshield.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="complaint_drafts")
public class ComplaintDraft {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "redacted_summary", nullable = false, length = 2000)
    private String redactedSummary;

    @Column(name = "scam_category", nullable = false, length = 100)
    private String scamCategory;

    @Column(name = "risk_score", nullable = false)
    private int riskScore;

    @Column(name = "incident_timestamp")
    private Instant incidentTimestamp;

    @Column(name = "risk_level", length = 16)
    private String riskLevel;

    @Column(name = "evidence_redacted_message", columnDefinition = "text")
    private String evidenceRedactedMessage;

    @Column(name = "evidence_indicators_json", columnDefinition = "text")
    private String evidenceIndicatorsJson;

    @Column(name = "draft_body", nullable = false, length = 4000)
    private String draftBody;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private ComplaintStatus status = ComplaintStatus.PENDING_CONFIRMATION;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    protected ComplaintDraft() {
    }

    public ComplaintDraft(String redactedSummary, String scamCategory, int riskScore, String draftBody) {
        this.redactedSummary = redactedSummary;
        this.scamCategory = scamCategory;
        this.riskScore = riskScore;
        this.draftBody = draftBody;
        this.status = ComplaintStatus.PENDING_CONFIRMATION;
    }

    public ComplaintDraft(String redactedSummary, String scamCategory, int riskScore, String draftBody,
                          Instant incidentTimestamp, String riskLevel, String evidenceRedactedMessage,
                          String evidenceIndicatorsJson) {
        this(redactedSummary, scamCategory, riskScore, draftBody);
        this.incidentTimestamp = incidentTimestamp;
        this.riskLevel = riskLevel;
        this.evidenceRedactedMessage = evidenceRedactedMessage;
        this.evidenceIndicatorsJson = evidenceIndicatorsJson;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.status == null) {
            this.status = ComplaintStatus.PENDING_CONFIRMATION;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void confirm() {
        if (this.status == ComplaintStatus.PENDING_CONFIRMATION) {
            this.status = ComplaintStatus.CONFIRMED;
            this.confirmedAt = Instant.now();
        }
    }

    public void dismiss() {
        if (this.status == ComplaintStatus.PENDING_CONFIRMATION) {
            this.status = ComplaintStatus.DISMISSED;
        }
    }

    public UUID getId() {
        return id;
    }

    public String getRedactedSummary() {
        return redactedSummary;
    }

    public String getScamCategory() {
        return scamCategory;
    }

    public int getRiskScore() {
        return riskScore;
    }

    public Instant getIncidentTimestamp() {
        return incidentTimestamp;
    }

    public String getRiskLevel() {
        return riskLevel;
    }

    public String getEvidenceRedactedMessage() {
        return evidenceRedactedMessage;
    }

    public String getEvidenceIndicatorsJson() {
        return evidenceIndicatorsJson;
    }

    public String getDraftBody() {
        return draftBody;
    }

    public ComplaintStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public void setStatus(ComplaintStatus status) {
        this.status = status;
    }
}
