package com.scamshield.service;

import com.scamshield.dto.ExtractedIndicatorDto;
import com.scamshield.model.IndicatorType;
import com.scamshield.model.ScamIndicator;
import com.scamshield.repository.ScamIndicatorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class IndicatorExtractorService {

    private static final Pattern UPI_PATTERN =
            Pattern.compile("\\b[a-zA-Z0-9._-]{2,256}@[a-zA-Z0-9.-]{2,64}\\b");
    private static final Pattern URL_PATTERN =
            Pattern.compile("https?://[^\\s<>\"'()\\[\\]]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("(?<!\\d)(?:\\+91[-\\s]?|0)?[6-9]\\d{9}(?!\\d)");

    private final ScamIndicatorRepository indicatorRepository;

    public IndicatorExtractorService(ScamIndicatorRepository indicatorRepository) {
        this.indicatorRepository = indicatorRepository;
    }

    @Transactional
    public List<ExtractedIndicatorDto> extractAndRecord(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return List.of();
        }

        Map<String, IndicatorKey> candidates = new LinkedHashMap<>();

        Matcher urlMatcher = URL_PATTERN.matcher(rawText);
        while (urlMatcher.find()) {
            String url = urlMatcher.group().replaceAll("[.,;!?]+$", "").trim();
            if (!url.isBlank()) {
                addCandidate(candidates, IndicatorType.URL, url);
                String host = extractHost(url);
                if (host != null && !host.isBlank()) {
                    addCandidate(candidates, IndicatorType.DOMAIN, host.toLowerCase(Locale.ROOT));
                }
            }
        }

        Matcher upiMatcher = UPI_PATTERN.matcher(rawText);
        while (upiMatcher.find()) {
            String token = upiMatcher.group().trim();
            if (isLikelyUpiId(token)) {
                addCandidate(candidates, IndicatorType.UPI_ID, token.toLowerCase(Locale.ROOT));
            } else {
                addCandidate(candidates, IndicatorType.EMAIL, token.toLowerCase(Locale.ROOT));
            }
        }

        Matcher phoneMatcher = PHONE_PATTERN.matcher(rawText);
        while (phoneMatcher.find()) {
            String digitsOnly = phoneMatcher.group().replaceAll("\\D", "");
            if (digitsOnly.length() == 12 && digitsOnly.startsWith("91")) {
                digitsOnly = digitsOnly.substring(2);
            } else if (digitsOnly.length() == 11 && digitsOnly.startsWith("0")) {
                digitsOnly = digitsOnly.substring(1);
            }
            if (digitsOnly.length() == 10) {
                addCandidate(candidates, IndicatorType.PHONE, "+91" + digitsOnly);
            }
        }

        List<ExtractedIndicatorDto> results = new ArrayList<>();
        for (IndicatorKey key : candidates.values()) {
            ScamIndicator indicator = indicatorRepository
                    .findByIndicatorTypeAndIndicatorValue(key.type(), key.value())
                    .map(existing -> {
                        existing.setReportedCount(existing.getReportedCount() + 1);
                        return indicatorRepository.save(existing);
                    })
                    .orElseGet(() -> indicatorRepository.save(
                            new ScamIndicator(key.type(), key.value())
                    ));

            results.add(new ExtractedIndicatorDto(
                    indicator.getIndicatorType(),
                    indicator.getIndicatorValue(),
                    indicator.getReportedCount()
            ));
        }

        return results;
    }

    private void addCandidate(Map<String, IndicatorKey> map, IndicatorType type, String value) {
        String mapKey = type.name() + ":" + value;
        map.putIfAbsent(mapKey, new IndicatorKey(type, value));
    }

    private String extractHost(String url) {
        try {
            URI uri = URI.create(url);
            return uri.getHost();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private boolean isLikelyUpiId(String token) {
        int atIndex = token.indexOf('@');
        if (atIndex <= 0) {
            return false;
        }
        String handle = token.substring(atIndex + 1).toLowerCase(Locale.ROOT);
        return !handle.endsWith(".com")
                && !handle.endsWith(".in")
                && !handle.endsWith(".org")
                && !handle.endsWith(".net")
                && !handle.endsWith(".edu");
    }

    private record IndicatorKey(IndicatorType type, String value) {
    }
}