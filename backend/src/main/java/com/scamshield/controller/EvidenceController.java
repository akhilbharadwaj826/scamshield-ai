package com.scamshield.controller;

import com.scamshield.dto.EvidenceReport;
import com.scamshield.service.EvidencePdfRenderer;
import com.scamshield.service.EvidenceService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/complaints")
public class EvidenceController {
    private final EvidenceService evidenceService;
    private final EvidencePdfRenderer renderer;

    public EvidenceController(EvidenceService evidenceService, EvidencePdfRenderer renderer) {
        this.evidenceService = evidenceService;
        this.renderer = renderer;
    }

    @GetMapping(value = "/{id}/evidence.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
        byte[] pdf = renderer.render(evidenceService.getReport(id));
        String disposition = ContentDisposition.attachment()
                .filename("scamshield-evidence-" + id + ".pdf").build().toString();
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(pdf);
    }

    @GetMapping("/{id}/evidence")
    public EvidenceReport report(@PathVariable UUID id) {
        return evidenceService.getReport(id);
    }
}
