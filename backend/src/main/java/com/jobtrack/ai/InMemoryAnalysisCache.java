package com.jobtrack.ai;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.cache", name = "redis-enabled", havingValue = "false", matchIfMissing = true)
public class InMemoryAnalysisCache implements AnalysisCache {
    private static final int MAX_ENTRIES = 2_000;
    private final ConcurrentHashMap<String, CachedAnalysis> values = new ConcurrentHashMap<>();

    @Override public Optional<CachedAnalysis> get(String key) { return Optional.ofNullable(values.get(key)); }

    @Override public void put(String key, CachedAnalysis value) {
        if (values.size() >= MAX_ENTRIES && !values.containsKey(key)) {
            String oldestKey = values.keys().hasMoreElements() ? values.keys().nextElement() : null;
            if (oldestKey != null) values.remove(oldestKey);
        }
        values.put(key, value);
    }
}
