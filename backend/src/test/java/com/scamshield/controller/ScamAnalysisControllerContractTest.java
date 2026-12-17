package com.scamshield.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scamshield.dto.AnalyzeResponse;
import com.scamshield.dto.ExtractedIndicatorDto;
import com.scamshield.exception.GlobalExceptionHandler;
import com.scamshield.exception.RateLimitExceededException;
import com.scamshield.model.ComplaintStatus;
import com.scamshield.model.IndicatorType;
import com.scamshield.service.ScamAnalysisService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ScamAnalysisControllerContractTest {

    @Mock
    private ScamAnalysisService service;

    private MockMvc mvc;
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ScamAnalysisController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void analyzeReturnsTheCompleteResponseContract() throws Exception {
        UUID id = UUID.fromString("00000000-0000-0000-0000-000000000001");
        AnalyzeResponse response = new AnalyzeResponse(
                88, "HIGH", "KYC_BANK_FRAUD", "Call [REDACTED_PHONE]",
                List.of("Urgent request"), List.of("Do not share OTP"),
                List.of(new ExtractedIndicatorDto(IndicatorType.PHONE, "9876543210", 3)),
                id, ComplaintStatus.PENDING_CONFIRMATION, "Draft complaint", false);
        when(service.analyze("Call 9876543210", "192.0.2.1")).thenReturn(response);

        String body = mvc.perform(post("/api/v1/analyze")
                        .header("X-Forwarded-For", "192.0.2.1, 192.0.2.2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Call 9876543210\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(json.readTree(body)).isEqualTo(json.readTree("""
                {
                  "riskScore": 88,
                  "riskLevel": "HIGH",
                  "scamCategory": "KYC_BANK_FRAUD",
                  "redactedMessage": "Call [REDACTED_PHONE]",
                  "redFlags": ["Urgent request"],
                  "recommendedActions": ["Do not share OTP"],
                  "extractedIndicators": [{"type":"PHONE","value":"9876543210","reportedCount":3}],
                  "complaintDraftId": "00000000-0000-0000-0000-000000000001",
                  "complaintStatus": "PENDING_CONFIRMATION",
                  "draftComplaintBody": "Draft complaint",
                  "cached": false
                }
                """));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"message\":\"\"}", "{\"message\":\"   \"}"})
    void rejectsMissingOrBlankMessage(String body) throws Exception {
        mvc.perform(post("/api/v1/analyze").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.details.message").value("Message text must not be blank"));
        verifyNoInteractions(service);
    }

    @Test
    void mapsRateLimitExceptionToTooManyRequests() throws Exception {
        when(service.analyze("Hello", "127.0.0.1"))
                .thenThrow(new RateLimitExceededException("Rate limit exceeded"));

        mvc.perform(post("/api/v1/analyze").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hello\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.error").value("Too Many Requests"))
                .andExpect(jsonPath("$.message").value("Rate limit exceeded"));
    }
}
