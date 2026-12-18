package com.scamshield.service;

import com.scamshield.dto.EvidenceReport;
import com.scamshield.dto.ExtractedIndicatorDto;
import com.scamshield.model.IndicatorType;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EvidencePdfRendererTest {
    private final EvidencePdfRenderer renderer = new EvidencePdfRenderer();
    private final UUID id = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    void rendersReadableRedactedPdf() throws Exception {
        var report = new EvidenceReport(id, Instant.parse("2026-01-01T10:00:00Z"), 88, "HIGH",
                "KYC_BANK_FRAUD", "Call 9000000000 — urgent 😀",
                List.of(new ExtractedIndicatorDto(IndicatorType.PHONE, "9000000000", 2)),
                List.of(), "Email test@example.com. OTP 482615.");
        byte[] bytes = renderer.render(report);
        assertThat(new String(bytes, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
        try (var document = Loader.loadPDF(bytes)) {
            String text = new PDFTextStripper().getText(document);
            assertThat(text).contains(id.toString(), "HIGH", "KYC_BANK_FRAUD", "Redacted Message",
                    "PHONE", "None recorded", "Confirmed Complaint Text")
                    .doesNotContain("9000000000", "test@example.com", "482615");
        }
    }

    @Test
    void wrapsAndPaginatesLongText() throws Exception {
        String text = ("A long paragraph with words and punctuation. ".repeat(10) + "\n").repeat(30)
                + "x".repeat(1000);
        var report = new EvidenceReport(id, Instant.EPOCH, 75, "HIGH", "OTHER",
                text, List.of(), List.of(), text);
        try (var document = Loader.loadPDF(renderer.render(report))) {
            assertThat(document.getNumberOfPages()).isGreaterThan(1);
            assertThat(new PDFTextStripper().getText(document)).contains("Confirmed Complaint Text");
        }
    }
}
