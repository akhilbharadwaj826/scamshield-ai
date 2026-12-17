package com.scamshield.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class ScamShieldFeaturePropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(FeatureConfiguration.class);

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ScamShieldFeatureProperties.class)
    static class FeatureConfiguration {
    }

    @Test
    void bindsDefaults() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(ScamShieldFeatureProperties.class);
            assertThat(context.getBean(ScamShieldFeatureProperties.class))
                    .isEqualTo(new ScamShieldFeatureProperties(true, false, false, false, false));
        });
    }

    @Test
    void bindsOverrides() {
        runner.withPropertyValues(
                "scamshield.features.evidence=false",
                "scamshield.features.enrichment=true",
                "scamshield.features.ocr=true",
                "scamshield.features.kafka=true",
                "scamshield.features.telegram=true"
        ).run(context -> assertThat(context.getBean(ScamShieldFeatureProperties.class))
                .isEqualTo(new ScamShieldFeatureProperties(false, true, true, true, true)));
    }
}
