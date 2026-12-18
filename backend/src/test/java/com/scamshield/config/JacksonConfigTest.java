package com.scamshield.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class JacksonConfigTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(JacksonConfig.class);

    record Timestamped(Instant timestamp) {}

    @Test
    void providesJackson2MapperWithJavaTimeSupport() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(ObjectMapper.class);
            ObjectMapper mapper = context.getBean(ObjectMapper.class);
            Instant timestamp = Instant.parse("2026-01-01T10:00:00Z");
            String json = mapper.writeValueAsString(new Timestamped(timestamp));
            assertThat(json).contains(timestamp.toString());
            assertThat(mapper.readValue(json, Timestamped.class).timestamp()).isEqualTo(timestamp);
        });
    }
}
