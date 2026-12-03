package com.scamshield.dto;

import com.scamshield.model.IndicatorType;

public record ExtractedIndicatorDto(IndicatorType type,
                                    String value,
                                    int reportedCount) {
}
