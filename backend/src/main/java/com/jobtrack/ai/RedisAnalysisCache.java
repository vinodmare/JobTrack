package com.jobtrack.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Duration;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Redis-backed report cache with a content-hash key supplied by ResumeAnalysisService. */
@Component
@ConditionalOnProperty(prefix = "app.cache", name = "redis-enabled", havingValue = "true")
public class RedisAnalysisCache implements AnalysisCache {
    private static final Duration TTL = Duration.ofHours(24);
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public RedisAnalysisCache(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    @Override
    public Optional<CachedAnalysis> get(String key) {
        String cacheKey = redisKey(key);
        String value = redis.opsForValue().get(cacheKey);
        if (value == null) return Optional.empty();
        try {
            return Optional.of(mapper.readValue(value, CachedAnalysis.class));
        } catch (IOException ex) {
            redis.delete(cacheKey);
            return Optional.empty();
        }
    }

    @Override
    public void put(String key, CachedAnalysis value) {
        try {
            redis.opsForValue().set(redisKey(key), mapper.writeValueAsString(value), TTL);
        } catch (IOException ex) {
            throw new IllegalStateException("Resume analysis cache could not be serialized", ex);
        }
    }

    private static String redisKey(String key) { return "jobtrack:resume-analysis:" + key; }
}
