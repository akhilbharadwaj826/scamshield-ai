package com.scamshield.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class PiiRedactionServiceTest {

    private final PiiRedactionService service = new PiiRedactionService();

    @ParameterizedTest
    @CsvSource({
            "'Call 9000000000', 'Call [REDACTED_PHONE]'",
            "'Call +91-9000000000', 'Call [REDACTED_PHONE]'",
            "'Email test@example.com', 'Email [REDACTED_EMAIL]'",
            "'ID 1234 5678 9012', 'ID [REDACTED_ID]'",
            "'ID 1234-5678-9012', 'ID [REDACTED_ID]'",
            "'ID 123456789012', 'ID [REDACTED_ID]'",
            "'PAN ABCDE1234F', 'PAN [REDACTED_PAN]'",
            "'Account 1234567890123456', 'Account [REDACTED_ACCOUNT]'"
    })
    void redactsSupportedPatterns(String input, String expected) {
        assertThat(service.redact(input)).isEqualTo(expected);
    }

    @Test
    void preservesTextWithoutSupportedPatterns() {
        String text = "Alice shared an update with Ravi at the office.";
        assertThat(service.redact(text)).isEqualTo(text);
    }

    @Test
    void currentlyLeavesStandaloneUpiUrlsAndOtpsUnchanged() {
        String text = "Pay test@bank or visit https://example.com. OTP 482615.";
        assertThat(service.redact(text)).isEqualTo(text);
    }

    @Test
    void returnsEmptyForNullOrBlankInput() {
        assertThat(service.redact(null)).isEmpty();
        assertThat(service.redact("   ")).isEmpty();
    }
}
