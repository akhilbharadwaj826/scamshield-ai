package com.scamshield.service;

import com.scamshield.exception.RateLimitExceededException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class RateLimiterService {

    private static final String KEY_PREFIX = "scamshield:ratelimit:";

    private final StringRedisTemplate redisTemplate;
    private final int maxRequestsPerMinute;

    public RateLimiterService(
            StringRedisTemplate redisTemplate,
            @Value("${app.rate-limit.requests-per-minute:10}") int maxRequestsPerMinute
    ) {
        this.redisTemplate = redisTemplate;
        this.maxRequestsPerMinute = maxRequestsPerMinute;
    }

    public void checkRateLimit(String clientKey) {
        String key = KEY_PREFIX + (clientKey == null || clientKey.isBlank() ? "unknown" : clientKey);
        Long currentCount = redisTemplate.opsForValue().increment(key);

        if (currentCount != null && currentCount == 1L) {
            redisTemplate.expire(key, Duration.ofMinutes(1));
        }

        if (currentCount != null && currentCount > maxRequestsPerMinute) {
            throw new RateLimitExceededException(
                    "Rate limit exceeded: maximum " + maxRequestsPerMinute + " requests per minute."
            );
        }
    }
}