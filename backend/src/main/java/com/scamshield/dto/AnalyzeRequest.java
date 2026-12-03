package com.scamshield.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnalyzeRequest(@NotBlank(message = "Message text must not be blank")
                             @Size(max = 5000, message = "Message text must not exceed 5000 characters")
                             String message) {
}
