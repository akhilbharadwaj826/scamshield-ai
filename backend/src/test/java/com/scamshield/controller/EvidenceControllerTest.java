package com.scamshield.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scamshield.config.ScamShieldFeatureProperties;
import com.scamshield.exception.GlobalExceptionHandler;
import com.scamshield.model.ComplaintDraft;
import com.scamshield.model.ComplaintStatus;
import com.scamshield.repository.ComplaintDraftRepository;
import com.scamshield.service.EvidencePdfRenderer;
import com.scamshield.service.EvidenceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class EvidenceControllerTest {
    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    @Mock private ComplaintDraftRepository repository;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var service = new EvidenceService(repository,
                new ScamShieldFeatureProperties(true, false, false, false, false), new ObjectMapper());
        mvc = MockMvcBuilders.standaloneSetup(new EvidenceController(service, new EvidencePdfRenderer()))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void returnsPdfAttachmentForConfirmedComplaint() throws Exception {
        ComplaintDraft draft = new ComplaintDraft("Summary", "OTHER", 80, "Complaint");
        ReflectionTestUtils.setField(draft, "id", ID);
        draft.setStatus(ComplaintStatus.CONFIRMED);
        when(repository.findById(ID)).thenReturn(Optional.of(draft));
        mvc.perform(get("/api/v1/complaints/{id}/evidence.pdf", ID))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"scamshield-evidence-" + ID + ".pdf\""));
    }

    @Test
    void returnsConflictForPendingComplaint() throws Exception {
        when(repository.findById(ID)).thenReturn(Optional.of(new ComplaintDraft("Summary", "OTHER", 80, "Draft")));
        mvc.perform(get("/api/v1/complaints/{id}/evidence.pdf", ID))
                .andExpect(status().isConflict());
    }

    @Test
    void returnsNotFoundForUnknownComplaint() throws Exception {
        when(repository.findById(ID)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/complaints/{id}/evidence.pdf", ID))
                .andExpect(status().isNotFound());
    }
}
