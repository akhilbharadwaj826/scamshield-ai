package com.scamshield.service;

import org.springframework.stereotype.Service;

import java.util.regex.Pattern;

@Service
public class PiiRedactionService {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("(?<!\\d)(?:\\+91[-\\s]?|0)?[6-9]\\d{9}(?!\\d)");
    private static final Pattern AADHAAR_PATTERN =
            Pattern.compile("(?<!\\d)\\d{4}[\\s-]?\\d{4}[\\s-]?\\d{4}(?!\\d)");
    private static final Pattern PAN_PATTERN =
            Pattern.compile("\\b[A-Z]{5}\\d{4}[A-Z]\\b");
    private static final Pattern LONG_ACCOUNT_PATTERN =
            Pattern.compile("(?<!\\d)\\d{13,18}(?!\\d)");

    public String redact(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return "";
        }

        String result = rawText;
        result = EMAIL_PATTERN.matcher(result).replaceAll("[REDACTED_EMAIL]");
        result = AADHAAR_PATTERN.matcher(result).replaceAll("[REDACTED_ID]");
        result = PAN_PATTERN.matcher(result).replaceAll("[REDACTED_PAN]");
        result = LONG_ACCOUNT_PATTERN.matcher(result).replaceAll("[REDACTED_ACCOUNT]");
        result = PHONE_PATTERN.matcher(result).replaceAll("[REDACTED_PHONE]");
        return result;
    }
}