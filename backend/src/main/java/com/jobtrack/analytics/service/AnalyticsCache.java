package com.jobtrack.analytics.service;

import com.jobtrack.analytics.dto.AnalyticsResponse;
import java.util.Optional;

public interface AnalyticsCache {
    Optional<AnalyticsResponse> get(long userId);
    void put(long userId, AnalyticsResponse response);
    void evict(long userId);
}
