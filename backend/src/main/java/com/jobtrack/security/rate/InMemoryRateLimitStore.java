package com.jobtrack.security.rate;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Process-local store for tests and local development without Redis. */
@Component
@ConditionalOnProperty(prefix = "app.cache", name = "redis-enabled", havingValue = "false", matchIfMissing = true)
public class InMemoryRateLimitStore implements RateLimitStore {
    private final ConcurrentHashMap<String, Counter> values = new ConcurrentHashMap<>();

    @Override
    public long increment(String key, Duration ttl) {
        Instant now = Instant.now();
        Counter next = values.compute(key, (ignored, current) -> {
            if (current == null || !current.expiresAt().isAfter(now)) {
                return new Counter(1, now.plus(safeTtl(ttl)));
            }
            return new Counter(current.value() + 1, current.expiresAt());
        });
        pruneExpired(now);
        return next.value();
    }

    @Override
    public void clear(String key) { values.remove(key); }

    @Override
    public synchronized QuotaResult acquireQuota(String minuteKey, Duration minuteTtl, int minuteLimit,
                                                  String dayKey, Duration dayTtl, int dayLimit) {
        Instant now = Instant.now();
        Counter minute = current(minuteKey, now);
        Counter day = current(dayKey, now);
        if (minute.value() >= minuteLimit) return QuotaResult.MINUTE_LIMIT;
        if (day.value() >= dayLimit) return QuotaResult.DAY_LIMIT;
        values.put(minuteKey, incremented(minute, now, minuteTtl));
        values.put(dayKey, incremented(day, now, dayTtl));
        pruneExpired(now);
        return QuotaResult.ALLOWED;
    }

    private Counter current(String key, Instant now) {
        Counter counter = values.get(key);
        return counter == null || !counter.expiresAt().isAfter(now) ? new Counter(0, now) : counter;
    }

    private static Counter incremented(Counter current, Instant now, Duration ttl) {
        return new Counter(current.value() + 1,
                current.value() == 0 ? now.plus(safeTtl(ttl)) : current.expiresAt());
    }

    private void pruneExpired(Instant now) {
        values.entrySet().removeIf(entry -> !entry.getValue().expiresAt().isAfter(now));
    }

    private static Duration safeTtl(Duration ttl) {
        return ttl == null || ttl.isNegative() || ttl.isZero() ? Duration.ofSeconds(1) : ttl;
    }

    private record Counter(long value, Instant expiresAt) { }
}
