package com.jobtrack.jobs.service;

import com.jobtrack.exception.TooManyRequestsException;
import com.jobtrack.security.rate.RateLimitStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JSearchRequestQuota {
    private static final int REQUESTS_PER_MINUTE = 30;
    private final RateLimitStore store;
    private final Clock clock;
    private final int providerMonthlyBudget;

    public JSearchRequestQuota(RateLimitStore store, Clock analysisClock,
                               @Value("${app.jsearch.monthly-request-budget:180}") int providerMonthlyBudget) {
        this.store = store;
        this.clock = analysisClock;
        this.providerMonthlyBudget = providerMonthlyBudget;
    }

    public void acquire(long userId, String operation) {
        long epochSecond = clock.instant().getEpochSecond();
        long minute = epochSecond / 60;
        Duration ttl = Duration.ofSeconds(Math.max(1, 60 - epochSecond % 60));
        long count = store.increment("jobtrack:jsearch:" + operation + ":user:" + userId + ":minute:" + minute, ttl);
        if (count > REQUESTS_PER_MINUTE) throw new TooManyRequestsException("Job search rate limit reached; try again in a minute");
    }

    public void acquireProviderRequest() {
        if (providerMonthlyBudget <= 0) return;
        Instant now = clock.instant();
        YearMonth month = YearMonth.from(now.atZone(ZoneOffset.UTC));
        Instant reset = month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        long count = store.increment("jobtrack:jsearch:provider:month:" + month, Duration.between(now, reset));
        if (count > providerMonthlyBudget)
            throw new TooManyRequestsException("The configured monthly JSearch request budget is exhausted; adjust JSEARCH_MONTHLY_REQUEST_BUDGET after reviewing your provider plan.");
    }
}
