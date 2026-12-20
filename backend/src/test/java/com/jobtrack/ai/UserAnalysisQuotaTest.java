package com.jobtrack.ai;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jobtrack.exception.TooManyRequestsException;
import com.jobtrack.security.rate.InMemoryRateLimitStore;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class UserAnalysisQuotaTest {
    @Test
    void enforcesPerMinuteAndDailyLimitsPerUser() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-18T00:00:00Z"), ZoneOffset.UTC);
        UserAnalysisQuota quota = new UserAnalysisQuota(1, 2, clock, new InMemoryRateLimitStore());
        quota.acquire(7);
        assertThatThrownBy(() -> quota.acquire(7)).isInstanceOf(TooManyRequestsException.class).hasMessageContaining("minute");
        quota.acquire(8);

        UserAnalysisQuota daily = new UserAnalysisQuota(3, 1, clock, new InMemoryRateLimitStore());
        daily.acquire(7);
        assertThatThrownBy(() -> daily.acquire(7)).isInstanceOf(TooManyRequestsException.class).hasMessageContaining("Daily");
    }
}
