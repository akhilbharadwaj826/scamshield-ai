package com.scamshield.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scamshield.dto.AnalyzeResponse;
import com.scamshield.model.ComplaintDraft;
import com.scamshield.model.ComplaintStatus;
import com.scamshield.repository.ComplaintDraftRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScamAnalysisServiceTest {

    @Mock
    private RateLimiterService rateLimiterService;
    @Mock
    private IndicatorExtractorService indicatorExtractorService;
    @Mock
    private PiiRedactionService piiRedactionService;
    @Mock
    private AnalysisCacheService analysisCacheService;
    @Mock
    private ComplaintDraftRepository complaintDraftRepository;
    @Mock
    private ChatClient.Builder chatClientBuilder;
    @Mock
    private ChatClient chatClient;
    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;
    @Mock
    private ChatClient.CallResponseSpec callResponseSpec;
    @Mock
    private ObjectProvider<VectorStore> vectorStoreProvider;

    private ScamAnalysisService scamAnalysisService;

    @BeforeEach
    void setUp() {
        when(chatClientBuilder.build()).thenReturn(chatClient);
        lenient().when(vectorStoreProvider.getIfAvailable()).thenReturn(null);
        scamAnalysisService = new ScamAnalysisService(
                rateLimiterService,
                indicatorExtractorService,
                piiRedactionService,
                analysisCacheService,
                complaintDraftRepository,
                chatClientBuilder,
                vectorStoreProvider,
                new ObjectMapper()
        );
    }

    @Test
    void highRiskMessageCreatesComplaintDraftAndNormalizesMarkdownLinks() {
        String raw = "Urgent KYC link [http://bad-link.xyz](http://bad-link.xyz) call 9876543210";
        when(indicatorExtractorService.extractAndRecord(anyString())).thenReturn(List.of());
        when(piiRedactionService.redact(anyString()))
                .thenReturn("Urgent KYC link http://bad-link.xyz call [REDACTED_PHONE]");
        when(analysisCacheService.getCachedAnalysis(anyString())).thenReturn(Optional.empty());

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("""
                {
                  "riskScore": 88,
                  "scamCategory": "KYC_BANK_FRAUD",
                  "redFlags": ["Urgent KYC link"],
                  "recommendedActions": ["Call 1930"],
                  "draftComplaintBody": "Fraudulent KYC SMS received."
                }
                """);

        UUID draftId = UUID.randomUUID();
        when(complaintDraftRepository.save(any(ComplaintDraft.class))).thenAnswer(inv -> {
            ComplaintDraft d = inv.getArgument(0);
            ReflectionTestUtils.setField(d, "id", draftId);
            return d;
        });

        AnalyzeResponse response = scamAnalysisService.analyze(raw, "127.0.0.1");

        assertThat(response.riskScore()).isEqualTo(88);
        assertThat(response.riskLevel()).isEqualTo("HIGH");
        assertThat(response.scamCategory()).isEqualTo("KYC_BANK_FRAUD");
        assertThat(response.redactedMessage()).doesNotContain("](");
        assertThat(response.complaintDraftId()).isEqualTo(draftId);
        assertThat(response.complaintStatus()).isEqualTo(ComplaintStatus.PENDING_CONFIRMATION);
        assertThat(response.cached()).isFalse();
        verify(complaintDraftRepository).save(any(ComplaintDraft.class));
    }

    @Test
    void lowRiskMessageSkipsComplaintDraft() {
        String raw = "See you at 6 PM for coffee.";
        when(indicatorExtractorService.extractAndRecord(anyString())).thenReturn(List.of());
        when(piiRedactionService.redact(anyString())).thenReturn(raw);
        when(analysisCacheService.getCachedAnalysis(anyString())).thenReturn(Optional.empty());

        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("""
                {
                  "riskScore": 0,
                  "scamCategory": "LEGITIMATE",
                  "redFlags": [],
                  "recommendedActions": ["No action required."],
                  "draftComplaintBody": ""
                }
                """);

        AnalyzeResponse response = scamAnalysisService.analyze(raw, "127.0.0.1");

        assertThat(response.riskScore()).isEqualTo(0);
        assertThat(response.riskLevel()).isEqualTo("LOW");
        assertThat(response.complaintDraftId()).isNull();
        assertThat(response.draftComplaintBody()).isEmpty();
        verify(complaintDraftRepository, never()).save(any());
    }
}