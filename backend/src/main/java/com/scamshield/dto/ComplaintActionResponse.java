package com.scamshield.dto;

import com.scamshield.model.ComplaintStatus;

import java.time.Instant;
import java.util.UUID;

public record ComplaintActionResponse(UUID id,
                                      ComplaintStatus status,
                                      String scamCategory,
                                      int riskScore,
                                      String draftBody,
                                      Instant confirmedAt) {
}
