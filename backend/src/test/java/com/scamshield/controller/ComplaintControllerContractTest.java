package com.scamshield.controller;

import com.scamshield.exception.GlobalExceptionHandler;
import com.scamshield.model.ComplaintDraft;
import com.scamshield.model.ComplaintStatus;
import com.scamshield.repository.ComplaintDraftRepository;
import com.scamshield.service.AnalysisCacheService;
import com.scamshield.service.ScamAnalysisService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ComplaintControllerContractTest {

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String SUMMARY = "Suspicious message";

    @Mock
    private ComplaintDraftRepository repository;
    @Mock
    private AnalysisCacheService cache;
    @Mock
    private ChatClient.Builder chatClientBuilder;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        // Complaint actions only use the repository and cache.
        when(chatClientBuilder.build()).thenReturn(null);
        ScamAnalysisService service = new ScamAnalysisService(
                null, null, null, cache, repository, chatClientBuilder, null, null);
        mvc = MockMvcBuilders.standaloneSetup(new ComplaintController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private ComplaintDraft draftWithStatus(ComplaintStatus status) {
        ComplaintDraft draft = new ComplaintDraft(SUMMARY, "KYC_BANK_FRAUD", 88, "Draft");
        ReflectionTestUtils.setField(draft, "id", ID);
        draft.setStatus(status);
        return draft;
    }

    @Test
    void confirmReturnsConfirmedAndEvictsCachedAnalysis() throws Exception {
        ComplaintDraft draft = draftWithStatus(ComplaintStatus.PENDING_CONFIRMATION);
        when(repository.findById(ID)).thenReturn(Optional.of(draft));
        when(repository.save(draft)).thenReturn(draft);

        mvc.perform(post("/api/v1/complaints/{id}/confirm", ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ID.toString()))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.scamCategory").value("KYC_BANK_FRAUD"))
                .andExpect(jsonPath("$.riskScore").value(88))
                .andExpect(jsonPath("$.draftBody").value("Draft"))
                .andExpect(jsonPath("$.confirmedAt").exists());
        verify(cache).evictAnalysis(SUMMARY);
    }

    @Test
    void dismissReturnsDismissedWithoutEvictingInCurrentImplementation() throws Exception {
        ComplaintDraft draft = draftWithStatus(ComplaintStatus.PENDING_CONFIRMATION);
        when(repository.findById(ID)).thenReturn(Optional.of(draft));
        when(repository.save(draft)).thenReturn(draft);

        mvc.perform(post("/api/v1/complaints/{id}/dismiss", ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ID.toString()))
                .andExpect(jsonPath("$.status").value("DISMISSED"));
        verify(cache, never()).evictAnalysis(any());
    }

    @ParameterizedTest
    @CsvSource({
            "confirm, CONFIRMED",
            "dismiss, DISMISSED",
            "confirm, DISMISSED",
            "dismiss, CONFIRMED"
    })
    void rejectsTransitionsFromFinalStates(String action, ComplaintStatus current) throws Exception {
        when(repository.findById(ID)).thenReturn(Optional.of(draftWithStatus(current)));

        mvc.perform(post("/api/v1/complaints/{id}/{action}", ID, action))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Complaint draft is already " + current));
        verify(repository, never()).save(any());
        verifyNoInteractions(cache);
    }

    @Test
    void unknownComplaintReturnsNotFound() throws Exception {
        when(repository.findById(ID)).thenReturn(Optional.empty());

        mvc.perform(post("/api/v1/complaints/{id}/confirm", ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Complaint draft not found: " + ID));
        verifyNoInteractions(cache);
    }
}
