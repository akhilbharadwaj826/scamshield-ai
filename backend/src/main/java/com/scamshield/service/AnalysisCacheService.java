package com.scamshield.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scamshield.dto.AnalyzeResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

@Service
public class AnalysisCacheService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisCacheService.class);
    private static final String KEY_PREFIX = "scamshield:cache:analysis:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Duration cacheTtl;

    public AnalysisCacheService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            @Value("${app.cache.analysis-ttl-hours:24}") long ttlHours
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.cacheTtl = Duration.ofHours(ttlHours);
    }

    public Optional<AnalyzeResponse> getCachedAnalysis(String redactedMessage) {
        String key = buildKey(redactedMessage);
        try {
            String json = redisTemplate.opsForValue().get(key);
            if (json == null || json.isBlank()) {
                return Optional.empty();
            }
            AnalyzeResponse cached = objectMapper.readValue(json, AnalyzeResponse.class);
            return Optional.of(new AnalyzeResponse(
                    cached.riskScore(),
                    cached.riskLevel(),
                    cached.scamCategory(),
                    cached.redactedMessage(),
                    cached.redFlags(),
                    cached.recommendedActions(),
                    cached.extractedIndicators(),
                    cached.complaintDraftId(),
                    cached.complaintStatus(),
                    cached.draftComplaintBody(),
                    true
            ));
        } catch (Exception ex) {
            log.warn("Failed to read analysis cache for key {}: {}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    public void cacheAnalysis(String redactedMessage, AnalyzeResponse response) {
        String key = buildKey(redactedMessage);
        try {
            String json = objectMapper.writeValueAsString(response);
            redisTemplate.opsForValue().set(key, json, cacheTtl);
        } catch (JsonProcessingException ex) {
            log.warn("Failed to serialize analysis response for caching: {}", ex.getMessage());
        } catch (Exception ex) {
            log.warn("Failed to write analysis cache for key {}: {}", key, ex.getMessage());
        }
    }

    private String buildKey(String redactedMessage) {
        String normalized = redactedMessage == null
                ? ""
                : redactedMessage.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return KEY_PREFIX + sha256Hex(normalized);
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available", ex);
        }
    }
    public void evictAnalysis(String redactedMessage) {
        if (redactedMessage == null || redactedMessage.isBlank()) {
            return;
        }
        redisTemplate.delete(buildKey(redactedMessage));
    }
}