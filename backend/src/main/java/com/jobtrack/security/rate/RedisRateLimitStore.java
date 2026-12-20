package com.jobtrack.security.rate;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/** Lua makes each increment/check/update atomic across all running backend tasks. */
@Component
@ConditionalOnProperty(prefix = "app.cache", name = "redis-enabled", havingValue = "true")
public class RedisRateLimitStore implements RateLimitStore {
    private static final DefaultRedisScript<Long> INCREMENT = new DefaultRedisScript<>(
            "local n = redis.call('INCR', KEYS[1]); " +
                    "if n == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]); end; return n;", Long.class);
    private static final DefaultRedisScript<Long> ACQUIRE_QUOTA = new DefaultRedisScript<>(
            "local m = tonumber(redis.call('GET', KEYS[1]) or '0'); " +
                    "local d = tonumber(redis.call('GET', KEYS[2]) or '0'); " +
                    "if m >= tonumber(ARGV[1]) then return 1; end; " +
                    "if d >= tonumber(ARGV[2]) then return 2; end; " +
                    "m = redis.call('INCR', KEYS[1]); if m == 1 then redis.call('EXPIRE', KEYS[1], ARGV[3]); end; " +
                    "d = redis.call('INCR', KEYS[2]); if d == 1 then redis.call('EXPIRE', KEYS[2], ARGV[4]); end; " +
                    "return 0;", Long.class);

    private final StringRedisTemplate redis;

    public RedisRateLimitStore(StringRedisTemplate redis) { this.redis = redis; }

    @Override
    public long increment(String key, Duration ttl) {
        Long result = redis.execute(INCREMENT, List.of(key), seconds(ttl));
        if (result == null) throw new IllegalStateException("Redis did not return a login counter");
        return result;
    }

    @Override
    public void clear(String key) { redis.delete(key); }

    @Override
    public QuotaResult acquireQuota(String minuteKey, Duration minuteTtl, int minuteLimit,
                                   String dayKey, Duration dayTtl, int dayLimit) {
        Long result = redis.execute(ACQUIRE_QUOTA, List.of(minuteKey, dayKey),
                Integer.toString(minuteLimit), Integer.toString(dayLimit), seconds(minuteTtl), seconds(dayTtl));
        if (result == null) throw new IllegalStateException("Redis did not return an AI quota result");
        return switch (result.intValue()) {
            case 1 -> QuotaResult.MINUTE_LIMIT;
            case 2 -> QuotaResult.DAY_LIMIT;
            default -> QuotaResult.ALLOWED;
        };
    }

    private static String seconds(Duration ttl) { return Long.toString(Math.max(1, ttl.toSeconds())); }
}
