package com.scamshield.controller;

import com.scamshield.dto.ComplaintActionResponse;
import com.scamshield.service.ScamAnalysisService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/complaints")
public class ComplaintController {

    private final ScamAnalysisService scamAnalysisService;

    public ComplaintController(ScamAnalysisService scamAnalysisService) {
        this.scamAnalysisService = scamAnalysisService;
    }

    @PostMapping("/{id}/confirm")
    public ResponseEntity<ComplaintActionResponse> confirm(@PathVariable UUID id) {
        return ResponseEntity.ok(scamAnalysisService.confirmComplaint(id));
    }

    @PostMapping("/{id}/dismiss")
    public ResponseEntity<ComplaintActionResponse> dismiss(@PathVariable UUID id) {
        return ResponseEntity.ok(scamAnalysisService.dismissComplaint(id));
    }
}