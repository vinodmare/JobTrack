package com.jobtrack.jobs.source;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** Small programmatic Resilience4j boundary so a failed feed cannot stall the other source. */
@Component
public class JobSourceExecutor {
    private final CircuitBreaker arbeitnow;
    private final CircuitBreaker adzuna;
    private final Retry retry;

    public JobSourceExecutor() {
        CircuitBreakerConfig breakerConfig = CircuitBreakerConfig.custom()
                .failureRateThreshold(50)
                .slidingWindowSize(6)
                .minimumNumberOfCalls(3)
                .waitDurationInOpenState(Duration.ofMinutes(2))
                .build();
        this.arbeitnow = CircuitBreaker.of("arbeitnow-jobs", breakerConfig);
        this.adzuna = CircuitBreaker.of("adzuna-jobs", breakerConfig);
        this.retry = Retry.of("job-source", RetryConfig.custom()
                .maxAttempts(2)
                .waitDuration(Duration.ofMillis(250))
                .retryExceptions(RuntimeException.class)
                .build());
    }

    public List<DiscoveredJobDraft> execute(String source, Supplier<List<DiscoveredJobDraft>> fetch) {
        CircuitBreaker breaker = source.equals("ARBEITNOW") ? arbeitnow : adzuna;
        Supplier<List<DiscoveredJobDraft>> guarded = Retry.decorateSupplier(retry,
                CircuitBreaker.decorateSupplier(breaker, fetch));
        return guarded.get();
    }
}
