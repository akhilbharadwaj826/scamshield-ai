package com.scamshield.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scamshield.config.ScamShieldFeatureProperties;
import com.scamshield.dto.ExtractedIndicatorDto;
import com.scamshield.exception.ResourceNotFoundException;
import com.scamshield.model.ComplaintDraft;
import com.scamshield.model.ComplaintStatus;
import com.scamshield.model.IndicatorType;
import com.scamshield.repository.ComplaintDraftRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EvidenceServiceTest {
    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final Instant INCIDENT = Instant.parse("2026-01-01T10:00:00Z");
    @Mock private ComplaintDraftRepository repository;
    private final ObjectMapper mapper = new ObjectMapper();
    private EvidenceService service;

    @BeforeEach
    void setUp() {
        service = new EvidenceService(repository,
                new ScamShieldFeatureProperties(true, false, false, false, false), mapper);
    }

    @Test
    void confirmedReportMasksLegacyTextAndIndicatorValues() {
        ComplaintDraft draft = new ComplaintDraft("Call 9000000000", "KYC_BANK_FRAUD", 88,
                "Contact test@example.com or use OTP 482615.", INCIDENT, "HIGH",
                "Call 9000000000", """
                [{"type":"PHONE","value":"9000000000","reportedCount":2}]
                """);
        ReflectionTestUtils.setField(draft, "id", ID);
        draft.setStatus(ComplaintStatus.CONFIRMED);
        when(repository.findById(ID)).thenReturn(Optional.of(draft));

        var report = service.getReport(ID);
        assertThat(report.complaintId()).isEqualTo(ID);
        assertThat(report.incidentTimestamp()).isEqualTo(INCIDENT);
        assertThat(report.redactedMessage()).isEqualTo("Call [REDACTED_PHONE]");
        assertThat(report.finalComplaintText()).doesNotContain("test@example.com", "482615");
        assertThat(report.extractedIndicators()).containsExactly(
                new ExtractedIndicatorDto(IndicatorType.PHONE, "[REDACTED]", 2));
        assertThat(report.enrichmentFindings()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = ComplaintStatus.class, names = {"PENDING_CONFIRMATION", "DISMISSED", "EXPIRED"})
    void rejectsUnconfirmedDrafts(ComplaintStatus status) {
        ComplaintDraft draft = new ComplaintDraft("Summary", "OTHER", 70, "Draft");
        draft.setStatus(status);
        when(repository.findById(ID)).thenReturn(Optional.of(draft));
        assertThatThrownBy(() -> service.getReport(ID)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsUnknownId() {
        when(repository.findById(ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getReport(ID)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void disabledFeatureReturnsNotFoundWithoutLoadingDraft() {
        var disabled = new EvidenceService(repository,
                new ScamShieldFeatureProperties(false, false, false, false, false), mapper);
        assertThatThrownBy(() -> disabled.getReport(ID)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void legacyDraftUsesCreationTimeAndDerivedRiskLevel() {
        ComplaintDraft draft = new ComplaintDraft("Call 9000000000", "OTHER", 75, "Draft");
        draft.setStatus(ComplaintStatus.CONFIRMED);
        ReflectionTestUtils.setField(draft, "createdAt", INCIDENT);
        when(repository.findById(ID)).thenReturn(Optional.of(draft));
        var report = service.getReport(ID);
        assertThat(report.incidentTimestamp()).isEqualTo(INCIDENT);
        assertThat(report.riskLevel()).isEqualTo("HIGH");
        assertThat(report.extractedIndicators()).isEmpty();
        assertThat(report.redactedMessage()).doesNotContain("9000000000");
    }
}
