package com.jobtrack.analytics.service;

import com.jobtrack.analytics.dto.AnalyticsResponse;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.cache", name = "redis-enabled", havingValue = "false", matchIfMissing = true)
public class InMemoryAnalyticsCache implements AnalyticsCache {
    private static final int MAX_ENTRIES = 10_000;
    private static final long TTL_SECONDS = 300;
    private final ConcurrentHashMap<Long, Entry> values = new ConcurrentHashMap<>();

    @Override public Optional<AnalyticsResponse> get(long userId) {
        Entry entry = values.get(userId);
        if (entry == null) return Optional.empty();
        if (entry.expiresAt().isBefore(Instant.now())) { values.remove(userId, entry); return Optional.empty(); }
        return Optional.of(entry.response());
    }
    @Override public void put(long userId, AnalyticsResponse response) {
        if (values.size() >= MAX_ENTRIES && !values.containsKey(userId)) values.keySet().stream().findAny().ifPresent(values::remove);
        values.put(userId, new Entry(response, Instant.now().plusSeconds(TTL_SECONDS)));
    }
    @Override public void evict(long userId) { values.remove(userId); }
    private record Entry(AnalyticsResponse response, Instant expiresAt) { }
}
