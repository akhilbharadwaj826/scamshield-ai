package com.scamshield.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "scamshield.features")
public record ScamShieldFeatureProperties(
        @DefaultValue("true") boolean evidence,
        @DefaultValue("false") boolean enrichment,
        @DefaultValue("false") boolean ocr,
        @DefaultValue("false") boolean kafka,
        @DefaultValue("false") boolean telegram
) {
}
