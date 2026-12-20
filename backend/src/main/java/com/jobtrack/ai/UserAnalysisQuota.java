package com.jobtrack.ai;

import com.jobtrack.exception.TooManyRequestsException;
import com.jobtrack.security.rate.RateLimitStore;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Per-user guardrails backed by Redis in production and an in-memory store in local/test profiles. */
@Component
public class UserAnalysisQuota {
    private final int perMinute;
    private final int perDay;
    private final Clock clock;
    private final RateLimitStore store;

    public UserAnalysisQuota(@Value("${app.ai.limits.per-minute:3}") int perMinute,
                             @Value("${app.ai.limits.per-day:10}") int perDay,
                             Clock analysisClock, RateLimitStore store) {
        this.perMinute = Math.max(1, perMinute);
        this.perDay = Math.max(1, perDay);
        this.clock = analysisClock;
        this.store = store;
    }

    public void acquire(long userId) {
        var now = clock.instant();
        long minute = now.getEpochSecond() / 60;
        LocalDate day = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        long minuteTtl = Math.max(1, 60 - (now.getEpochSecond() % 60));
        long dayTtl = Math.max(1, Duration.between(now,
                day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()).toSeconds());
        RateLimitStore.QuotaResult result = store.acquireQuota(
                "jobtrack:quota:user:" + userId + ":minute:" + minute, Duration.ofSeconds(minuteTtl), perMinute,
                "jobtrack:quota:user:" + userId + ":day:" + day, Duration.ofSeconds(dayTtl), perDay);
        if (result == RateLimitStore.QuotaResult.MINUTE_LIMIT) {
            throw new TooManyRequestsException("Analysis rate limit reached; try again in a minute");
        }
        if (result == RateLimitStore.QuotaResult.DAY_LIMIT) {
            throw new TooManyRequestsException("Daily analysis limit reached; try again tomorrow");
        }
    }
}