package com.scamshield.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scamshield.dto.ExtractedIndicatorDto;
import com.scamshield.model.ComplaintDraft;
import com.scamshield.model.IndicatorType;
import com.scamshield.repository.ComplaintDraftRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EvidenceSnapshotTest {
    @Mock private RateLimiterService limiter;
    @Mock private IndicatorExtractorService extractor;
    @Mock private PiiRedactionService redactor;
    @Mock private AnalysisCacheService cache;
    @Mock private ComplaintDraftRepository repository;
    @Mock private ChatClient.Builder builder;
    @Mock private ChatClient client;
    @Mock private ChatClient.ChatClientRequestSpec request;
    @Mock private ChatClient.CallResponseSpec response;
    @Mock private ObjectProvider<VectorStore> vectorStore;

    @Test
    void analysisStoresRedactedEvidenceSnapshotForNewDrafts() {
        var mapper = new ObjectMapper();
        when(builder.build()).thenReturn(client);
        when(extractor.extractAndRecord(anyString())).thenReturn(
                List.of(new ExtractedIndicatorDto(IndicatorType.PHONE, "9000000000", 2)));
        when(redactor.redact(anyString())).thenReturn("Call 9000000000");
        when(client.prompt()).thenReturn(request);
        when(request.system(anyString())).thenReturn(request);
        when(request.user(anyString())).thenReturn(request);
        when(request.call()).thenReturn(response);
        when(response.content()).thenReturn("""
                {"riskScore":88,"scamCategory":"KYC_BANK_FRAUD","redFlags":[],
                 "recommendedActions":[],"draftComplaintBody":"Complaint"}
                """);
        when(repository.save(any(ComplaintDraft.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var service = new ScamAnalysisService(limiter, extractor, redactor, cache, repository,
                builder, vectorStore, mapper);
        service.analyze("Call 9000000000", "192.0.2.1");

        var captor = ArgumentCaptor.forClass(ComplaintDraft.class);
        verify(repository).save(captor.capture());
        ComplaintDraft draft = captor.getValue();
        assertThat(draft.getIncidentTimestamp()).isNotNull();
        assertThat(draft.getRiskLevel()).isEqualTo("HIGH");
        assertThat(draft.getEvidenceRedactedMessage()).isEqualTo("Call [REDACTED_PHONE]");
        assertThat(EvidenceSnapshotCodec.decode(mapper, draft.getEvidenceIndicatorsJson()))
                .containsExactly(new ExtractedIndicatorDto(IndicatorType.PHONE, "[REDACTED]", 2));
    }
}
