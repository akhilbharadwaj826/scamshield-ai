package com.scamshield.service;

import com.scamshield.dto.EvidenceReport;
import com.scamshield.dto.ExtractedIndicatorDto;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

@Component
public class EvidencePdfRenderer {
    private static final float MARGIN = 48;
    private static final float FONT_SIZE = 11;
    private static final float LINE_HEIGHT = 15;
    private static final int MAX_TEXT = 8_000;
    private static final int MAX_ITEMS = 50;

    public byte[] render(EvidenceReport report) {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            try (Layout layout = new Layout(document)) {
                layout.heading("ScamShield Evidence Report");
                layout.metadata("Complaint ID: " + report.complaintId());
                layout.metadata("Incident timestamp: " + report.incidentTimestamp());
                layout.heading("Risk Assessment");
                layout.text("Risk score: " + report.riskScore());
                layout.text("Risk level: " + report.riskLevel());
                layout.text("Category: " + report.scamCategory());
                layout.heading("Redacted Message");
                layout.text(report.redactedMessage());
                layout.heading("Extracted Indicators");
                List<ExtractedIndicatorDto> indicators = EvidencePrivacy.maskIndicators(report.extractedIndicators());
                if (indicators.isEmpty()) {
                    layout.text("None recorded");
                }
                for (ExtractedIndicatorDto indicator : indicators.stream().limit(MAX_ITEMS).toList()) {
                    layout.text(indicator.type() + " " + indicator.value() + " (reported count: "
                            + indicator.reportedCount() + ")");
                }
                layout.heading("Enrichment Findings");
                if (report.enrichmentFindings() == null || report.enrichmentFindings().isEmpty()) {
                    layout.text("None recorded");
                } else {
                    report.enrichmentFindings().stream().limit(MAX_ITEMS).forEach(layout::text);
                }
                layout.heading("Confirmed Complaint Text");
                layout.text(report.finalComplaintText());
            }
            document.save(bytes);
            return bytes.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("Unable to render evidence PDF", ex);
        }
    }

    private static final class Layout implements AutoCloseable {
        private final PDDocument document;
        private final PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        private final PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        private PDPageContentStream stream;
        private float y;

        Layout(PDDocument document) throws IOException {
            this.document = document;
            newPage();
        }

        void heading(String text) {
            write(text, bold, 13, 19);
        }

        void text(String text) {
            write(text, regular, FONT_SIZE, LINE_HEIGHT);
        }

        void metadata(String text) {
            write(text, regular, FONT_SIZE, LINE_HEIGHT, false);
        }

        private void newPage() throws IOException {
            close();
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            y = page.getMediaBox().getHeight() - MARGIN;
        }

        private void write(String value, PDType1Font font, float size, float height) {
            write(value, font, size, height, true);
        }

        private void write(String value, PDType1Font font, float size, float height, boolean redact) {
            try {
                String bounded = value == null ? "" : value;
                if (bounded.length() > MAX_TEXT) {
                    // Drop the partial token at the boundary before redaction.
                    int end = MAX_TEXT;
                    while (end > 0 && !Character.isWhitespace(bounded.charAt(end - 1))) {
                        end--;
                    }
                    bounded = bounded.substring(0, end);
                }
                String safe = sanitize(redact ? EvidencePrivacy.redact(bounded) : bounded, font);
                float width = PDRectangle.A4.getWidth() - 2 * MARGIN;
                for (String paragraph : safe.split("\\R", -1)) {
                    StringBuilder line = new StringBuilder();
                    for (String word : paragraph.trim().split("\\s+")) {
                        String candidate = line.isEmpty() ? word : line + " " + word;
                        if (measure(candidate, font, size) <= width) {
                            line.setLength(0);
                            line.append(candidate);
                            continue;
                        }
                        if (!line.isEmpty()) {
                            draw(line.toString(), font, size, height);
                            line.setLength(0);
                        }
                        for (int i = 0; i < word.length(); i++) {
                            String next = line.toString() + word.charAt(i);
                            if (!line.isEmpty() && measure(next, font, size) > width) {
                                draw(line.toString(), font, size, height);
                                line.setLength(0);
                            }
                            line.append(word.charAt(i));
                        }
                    }
                    draw(line.toString(), font, size, height);
                }
            } catch (IOException ex) {
                throw new UncheckedIOException("Unable to lay out evidence PDF", ex);
            }
        }

        private float measure(String text, PDType1Font font, float size) throws IOException {
            return font.getStringWidth(text) / 1000 * size;
        }

        private void draw(String line, PDType1Font font, float size, float height) throws IOException {
            if (y - height < MARGIN) {
                newPage();
            }
            stream.beginText();
            stream.setFont(font, size);
            stream.newLineAtOffset(MARGIN, y);
            stream.showText(line);
            stream.endText();
            y -= height;
        }

        private String sanitize(String text, PDType1Font font) throws IOException {
            String normalized = text.replace('\u2018', '\'').replace('\u2019', '\'')
                    .replace('\u201c', '"').replace('\u201d', '"')
                    .replace('\u2013', '-').replace('\u2014', '-');
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < normalized.length();) {
                int codePoint = normalized.codePointAt(i);
                i += Character.charCount(codePoint);
                if (codePoint == '\n') {
                    result.append('\n');
                } else if (Character.isWhitespace(codePoint) || Character.isISOControl(codePoint)) {
                    result.append(' ');
                } else {
                    String character = new String(Character.toChars(codePoint));
                    try {
                        font.encode(character);
                        result.append(character);
                    } catch (IllegalArgumentException ex) {
                        result.append('?');
                    }
                }
            }
            return result.toString();
        }

        @Override
        public void close() throws IOException {
            if (stream != null) {
                stream.close();
                stream = null;
            }
        }
    }
}
