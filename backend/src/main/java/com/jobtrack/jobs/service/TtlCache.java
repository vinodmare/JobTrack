package com.jobtrack.jobs.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/** Small bounded process cache for provider searches; entries expire automatically after the configured TTL. */
final class TtlCache<K, V> {
    private final ConcurrentHashMap<K, Entry<V>> entries = new ConcurrentHashMap<>();
    private final Clock clock;
    private final Duration ttl;
    private final int maximumSize;

    TtlCache(Clock clock, Duration ttl, int maximumSize) {
        this.clock = clock;
        this.ttl = ttl;
        this.maximumSize = maximumSize;
    }

    V get(K key) {
        Entry<V> entry = entries.get(key);
        if (entry == null) return null;
        if (!entry.expiresAt().isAfter(clock.instant())) { entries.remove(key, entry); return null; }
        return entry.value();
    }

    void put(K key, V value) {
        Instant now = clock.instant();
        entries.put(key, new Entry<>(value, now.plus(ttl)));
        if (entries.size() > maximumSize) {
            entries.entrySet().removeIf(item -> !item.getValue().expiresAt().isAfter(now));
            if (entries.size() > maximumSize) {
                int excess = entries.size() - maximumSize;
                for (K expiredCandidate : entries.keySet()) { if (excess-- <= 0) break; entries.remove(expiredCandidate); }
            }
        }
    }

    private record Entry<V>(V value, Instant expiresAt) { }
}
