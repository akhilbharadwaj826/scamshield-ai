package com.scamshield.service;

import com.scamshield.dto.ExtractedIndicatorDto;

import java.util.List;
import java.util.regex.Pattern;

/** Additional masking for evidence, including legacy drafts and model-generated text. */
final class EvidencePrivacy {
    private static final PiiRedactionService REDACTOR = new PiiRedactionService();
    private static final Pattern URL = Pattern.compile("(?i)https?://[^\\s<>]+");
    private static final Pattern UPI = Pattern.compile("(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\b");
    private static final Pattern OTP = Pattern.compile("(?i)\\b(otp|pin|passcode|verification code)(\\s*[:=-]?\\s*)\\d{4,8}\\b");

    private EvidencePrivacy() {
    }

    static String redact(String text) {
        if (text == null) {
            return "";
        }
        String result = URL.matcher(text).replaceAll("[REDACTED_URL]");
        result = UPI.matcher(result).replaceAll("[REDACTED_EMAIL_OR_UPI]");
        result = OTP.matcher(result).replaceAll("$1$2[REDACTED_CODE]");
        return REDACTOR.redact(result);
    }

    static List<ExtractedIndicatorDto> maskIndicators(List<ExtractedIndicatorDto> indicators) {
        if (indicators == null) {
            return List.of();
        }
        return indicators.stream()
                .filter(i -> i != null && i.type() != null)
                .map(i -> new ExtractedIndicatorDto(i.type(), "[REDACTED]", i.reportedCount()))
                .toList();
    }
}
