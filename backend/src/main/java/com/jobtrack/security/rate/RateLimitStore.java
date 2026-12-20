package com.jobtrack.security.rate;

import java.time.Duration;

/** Atomic shared counters used for login throttling and per-user AI quotas. */
public interface RateLimitStore {
    long increment(String key, Duration ttl);
    void clear(String key);
    QuotaResult acquireQuota(String minuteKey, Duration minuteTtl, int minuteLimit,
                             String dayKey, Duration dayTtl, int dayLimit);

    enum QuotaResult { ALLOWED, MINUTE_LIMIT, DAY_LIMIT }
}
