package com.jobtrack.analytics.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtrack.analytics.dto.AnalyticsResponse;
import java.time.Duration;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.cache", name = "redis-enabled", havingValue = "true")
public class RedisAnalyticsCache implements AnalyticsCache {
    private static final Duration TTL = Duration.ofMinutes(5);
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public RedisAnalyticsCache(StringRedisTemplate redis, ObjectMapper mapper) { this.redis = redis; this.mapper = mapper; }
    @Override public Optional<AnalyticsResponse> get(long userId) {
        String value = redis.opsForValue().get(key(userId));
        if (value == null) return Optional.empty();
        try { return Optional.of(mapper.readValue(value, AnalyticsResponse.class)); }
        catch (java.io.IOException ex) { redis.delete(key(userId)); return Optional.empty(); }
    }
    @Override public void put(long userId, AnalyticsResponse response) {
        try { redis.opsForValue().set(key(userId), mapper.writeValueAsString(response), TTL); }
        catch (java.io.IOException ex) { throw new IllegalStateException("Analytics cache could not be serialized", ex); }
    }
    @Override public void evict(long userId) { redis.delete(key(userId)); }
    private static String key(long userId) { return "jobtrack:analytics:user:" + userId; }
}
