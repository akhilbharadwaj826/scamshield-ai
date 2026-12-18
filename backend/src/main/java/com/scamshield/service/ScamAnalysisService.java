package com.scamshield.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scamshield.dto.AnalyzeResponse;
import com.scamshield.dto.ComplaintActionResponse;
import com.scamshield.dto.ExtractedIndicatorDto;
import com.scamshield.exception.ResourceNotFoundException;
import com.scamshield.model.ComplaintDraft;
import com.scamshield.model.ComplaintStatus;
import com.scamshield.repository.ComplaintDraftRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ScamAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(ScamAnalysisService.class);
    private static final int HIGH_RISK_THRESHOLD = 70;

    private static final String SYSTEM_PROMPT = """
            You are ScamShield AI, an Indian cybercrime and financial fraud analyst.
            Analyze the user's redacted suspicious message and return ONLY valid JSON with no markdown fences or extra commentary.

            Required JSON schema:
            {
              "riskScore": <integer from 0 to 100>,
              "scamCategory": "<one of: UPI_PHISHING, IMPERSONATION_OTP_FRAUD, FAKE_JOB_OFFER, COURIER_CUSTOMS_SCAM, KYC_BANK_FRAUD, DIGITAL_ARREST, INVESTMENT_SCAM, LEGITIMATE, OTHER>",
              "redFlags": ["<specific red flag 1>", "<specific red flag 2>"],
              "recommendedActions": ["<actionable step 1>", "<actionable step 2>"],
              "draftComplaintBody": "<formal complaint summary suitable for India's National Cyber Crime Reporting Portal (cybercrime.gov.in / 1930) if riskScore is 70 or above, otherwise empty string>"
            }

            Guidelines:
            - Evaluate urgency tactics, impersonation of banks/police/customs/recruiters, suspicious links, remote-access apps (AnyDesk/QuickSupport), and payment or OTP requests.
            - Use any provided Playbook Context to ground your scamCategory, red flags, and recommended actions.
            - Write plain URLs only; never format URLs as Markdown links.
            - Output strictly valid JSON matching the keys above.
            """;

    private final RateLimiterService rateLimiterService;
    private final IndicatorExtractorService indicatorExtractorService;
    private final PiiRedactionService piiRedactionService;
    private final AnalysisCacheService analysisCacheService;
    private final ComplaintDraftRepository complaintDraftRepository;
    private final ChatClient chatClient;
    private final ObjectProvider<VectorStore> vectorStoreProvider;
    private final ObjectMapper objectMapper;

    public ScamAnalysisService(
            RateLimiterService rateLimiterService,
            IndicatorExtractorService indicatorExtractorService,
            PiiRedactionService piiRedactionService,
            AnalysisCacheService analysisCacheService,
            ComplaintDraftRepository complaintDraftRepository,
            ChatClient.Builder chatClientBuilder,
            ObjectProvider<VectorStore> vectorStoreProvider,
            ObjectMapper objectMapper
    ) {
        this.rateLimiterService = rateLimiterService;
        this.indicatorExtractorService = indicatorExtractorService;
        this.piiRedactionService = piiRedactionService;
        this.analysisCacheService = analysisCacheService;
        this.complaintDraftRepository = complaintDraftRepository;
        this.chatClient = chatClientBuilder.build();
        this.vectorStoreProvider = vectorStoreProvider;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AnalyzeResponse analyze(String rawMessage, String clientIp) {
        rateLimiterService.checkRateLimit(clientIp);

        // 0. Strip Markdown link formatting before extraction and redaction
        String normalizedMessage = normalizeMarkdownLinks(rawMessage);

        // 1. Extract scammer artifacts BEFORE redacting PII
        List<ExtractedIndicatorDto> indicators = indicatorExtractorService.extractAndRecord(normalizedMessage);

        // 2. Redact sensitive personal details before caching or calling external LLM
        String redactedMessage = piiRedactionService.redact(normalizedMessage);

        // 3. Return cached assessment if available
        Optional<AnalyzeResponse> cached = analysisCacheService.getCachedAnalysis(redactedMessage);
        if (cached.isPresent()) {
            AnalyzeResponse hit = cached.get();
            return new AnalyzeResponse(
                    hit.riskScore(),
                    hit.riskLevel(),
                    hit.scamCategory(),
                    hit.redactedMessage(),
                    hit.redFlags(),
                    hit.recommendedActions(),
                    indicators,
                    hit.complaintDraftId(),
                    hit.complaintStatus(),
                    hit.draftComplaintBody(),
                    true
            );
        }

        // 4. Retrieve RAG context if VectorStore is enabled
        String playbookContext = fetchPlaybookContext(redactedMessage);

        // 5. Call Groq via Spring AI ChatClient
        String userPrompt = buildUserPrompt(redactedMessage, indicators, playbookContext);
        String rawLlmReply = chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user(userPrompt)
                .call()
                .content();

        LlmAssessment assessment = parseAssessment(rawLlmReply);
        int boundedScore = Math.max(0, Math.min(100, assessment.riskScore()));
        String riskLevel = determineRiskLevel(boundedScore);

        UUID complaintDraftId = null;
        ComplaintStatus complaintStatus = null;
        String draftComplaintBody = assessment.draftComplaintBody() == null
                ? ""
                : normalizeMarkdownLinks(assessment.draftComplaintBody().trim());

        // 6. Create human-in-the-loop ComplaintDraft for high-risk messages
        String safeCategory = truncate(
                assessment.scamCategory() == null || assessment.scamCategory().isBlank()
                        ? "OTHER"
                        : assessment.scamCategory().trim(),
                100
        );

        if (boundedScore >= HIGH_RISK_THRESHOLD) {
            if (draftComplaintBody.isBlank()) {
                draftComplaintBody = buildFallbackComplaint(safeCategory, redactedMessage, indicators);
            }

            String summaryKey = truncate(redactedMessage, 2000);
            String finalDraftBody = truncate(draftComplaintBody, 4000);

            ComplaintDraft draft = complaintDraftRepository
                    .findFirstByRedactedSummaryAndStatusOrderByIdDesc(
                            summaryKey, ComplaintStatus.CONFIRMED)
                    .orElseGet(() -> complaintDraftRepository.save(
                            new ComplaintDraft(
                                    summaryKey,
                                    safeCategory,
                                    boundedScore,
                                            finalDraftBody,
                                            Instant.now(),
                                            riskLevel,
                                            EvidencePrivacy.redact(redactedMessage),
                                            EvidenceSnapshotCodec.encode(objectMapper, indicators)
                            )
                    ));

            complaintDraftId = draft.getId();
            complaintStatus = draft.getStatus();
            draftComplaintBody = draft.getDraftBody();
        }

        List<String> redFlags = assessment.redFlags() != null
                ? assessment.redFlags().stream().map(this::normalizeMarkdownLinks).toList()
                : List.of();

        List<String> recommendedActions = assessment.recommendedActions() != null
                ? assessment.recommendedActions()
                : List.of();

        AnalyzeResponse response = new AnalyzeResponse(
                boundedScore,
                riskLevel,
                safeCategory,
                redactedMessage,
                redFlags,
                recommendedActions,
                indicators,
                complaintDraftId,
                complaintStatus,
                draftComplaintBody,
                false
        );

        analysisCacheService.cacheAnalysis(redactedMessage, response);
        return response;
    }

    @Transactional
    public ComplaintActionResponse confirmComplaint(UUID complaintId) {
        ComplaintDraft draft = complaintDraftRepository.findById(complaintId)
                .orElseThrow(() -> new ResourceNotFoundException("Complaint draft not found: " + complaintId));

        if (draft.getStatus() != ComplaintStatus.PENDING_CONFIRMATION) {
            throw new IllegalStateException("Complaint draft is already " + draft.getStatus());
        }

        draft.confirm();
        ComplaintDraft saved = complaintDraftRepository.save(draft);
        analysisCacheService.evictAnalysis(saved.getRedactedSummary());

        return new ComplaintActionResponse(
                saved.getId(),
                saved.getStatus(),
                saved.getScamCategory(),
                saved.getRiskScore(),
                saved.getDraftBody(),
                saved.getConfirmedAt()
        );
    }

    @Transactional
    public ComplaintActionResponse dismissComplaint(UUID complaintId) {
        ComplaintDraft draft = complaintDraftRepository.findById(complaintId)
                .orElseThrow(() -> new ResourceNotFoundException("Complaint draft not found: " + complaintId));

        if (draft.getStatus() != ComplaintStatus.PENDING_CONFIRMATION) {
            throw new IllegalStateException("Complaint draft is already " + draft.getStatus());
        }

        draft.dismiss();
        ComplaintDraft saved = complaintDraftRepository.save(draft);

        return new ComplaintActionResponse(
                saved.getId(),
                saved.getStatus(),
                saved.getScamCategory(),
                saved.getRiskScore(),
                saved.getDraftBody(),
                saved.getConfirmedAt()
        );
    }

    private String fetchPlaybookContext(String redactedMessage) {
        if (redactedMessage == null || redactedMessage.isBlank()) {
            return "";
        }
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null) {
            return "";
        }
        try {
            List<Document> docs = vectorStore.similaritySearch(
                    SearchRequest.builder()
                            .query(redactedMessage)
                            .topK(3)
                            .similarityThreshold(0.35)
                            .build()
            );
            if (docs == null || docs.isEmpty()) {
                return "";
            }
            log.info("RAG retrieved {} playbooks: {}",
                    docs.size(),
                    docs.stream()
                            .map(d -> {
                                String slug = String.valueOf(d.getMetadata().getOrDefault("slug", "unknown"));
                                Object distObj = d.getMetadata().get("distance");
                                if (distObj instanceof Number n) {
                                    double dist = n.doubleValue();
                                    return String.format("%s (sim=%.4f, dist=%.4f)", slug, 1.0 - dist, dist);
                                }
                                return slug + " (score=" + d.getScore() + ")";
                            })
                            .toList());
            return docs.stream()
                    .map(this::formatPlaybookDocument)
                    .collect(Collectors.joining("\n\n---\n\n"));
        } catch (Exception ex) {
            log.warn("VectorStore search skipped due to error: {}", ex.getMessage());
            return "";
        }
    }

    private String formatPlaybookDocument(Document doc) {
        Map<String, Object> meta = doc.getMetadata();
        String title = String.valueOf(meta.getOrDefault("title", meta.getOrDefault("slug", "Playbook")));
        String scamType = String.valueOf(meta.getOrDefault("scam_type", ""));
        String severity = String.valueOf(meta.getOrDefault("severity", ""));

        StringBuilder header = new StringBuilder("### ").append(title);
        if (!scamType.isBlank() || !severity.isBlank()) {
            header.append(" (");
            if (!scamType.isBlank()) {
                header.append("type: ").append(scamType);
            }
            if (!severity.isBlank()) {
                if (!scamType.isBlank()) {
                    header.append(", ");
                }
                header.append("severity: ").append(severity);
            }
            header.append(")");
        }
        return header + "\n" + doc.getText();
    }

    private String buildUserPrompt(
            String redactedMessage,
            List<ExtractedIndicatorDto> indicators,
            String playbookContext
    ) {
        String indicatorSummary = indicators.isEmpty()
                ? "None extracted"
                : indicators.stream()
                .map(i -> i.type() + ": " + i.value() + " (reportedCount=" + i.reportedCount() + ")")
                .collect(Collectors.joining(", "));

        StringBuilder sb = new StringBuilder();
        sb.append("Redacted Message:\n").append(redactedMessage).append("\n\n");
        sb.append("Extracted Indicators:\n").append(indicatorSummary).append("\n");
        if (!playbookContext.isBlank()) {
            sb.append("\nRelevant Playbook Context:\n").append(playbookContext).append("\n");
        }
        return sb.toString();
    }

    private LlmAssessment parseAssessment(String rawReply) {
        if (rawReply == null || rawReply.isBlank()) {
            throw new IllegalStateException("Empty response received from LLM");
        }
        String cleaned = rawReply.trim();
        int firstBrace = cleaned.indexOf('{');
        int lastBrace = cleaned.lastIndexOf('}');
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            cleaned = cleaned.substring(firstBrace, lastBrace + 1);
        }
        try {
            return objectMapper.readValue(cleaned, LlmAssessment.class);
        } catch (JsonProcessingException ex) {
            log.error("Failed to parse LLM JSON reply: {}", rawReply, ex);
            throw new IllegalStateException("Failed to parse structured assessment from LLM", ex);
        }
    }

    private String determineRiskLevel(int score) {
        if (score >= 70) {
            return "HIGH";
        }
        if (score >= 40) {
            return "MEDIUM";
        }
        return "LOW";
    }

    private String buildFallbackComplaint(
            String category,
            String redactedMessage,
            List<ExtractedIndicatorDto> indicators
    ) {
        String indicatorLines = indicators.stream()
                .map(i -> "- " + i.type() + ": " + i.value())
                .collect(Collectors.joining("\n"));
        return "Suspected Cyber Fraud Report (" + category + ")\n"
                + "Extracted Indicators:\n" + (indicatorLines.isBlank() ? "- None" : indicatorLines) + "\n\n"
                + "Message Summary:\n" + redactedMessage;
    }

    private record LlmAssessment(
            int riskScore,
            String scamCategory,
            List<String> redFlags,
            List<String> recommendedActions,
            String draftComplaintBody
    ) {
    }

    private String normalizeMarkdownLinks(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }
        String cleaned = text.replaceAll("\\[[^\\]]*\\]\\((https?://[^\\s)]+)\\)", "$1");
        cleaned = cleaned.replaceAll("\\]\\(https?://[^\\s)]*\\)?", "");
        return cleaned.trim();
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
