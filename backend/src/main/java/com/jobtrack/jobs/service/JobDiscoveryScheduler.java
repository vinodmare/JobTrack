package com.jobtrack.jobs.service;

import com.jobtrack.jobs.source.JobSource;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Scheduled polling is opt-in and guarded by database leases across app instances. */
@Component
@ConditionalOnProperty(name = "app.job-discovery.enabled", havingValue = "true")
public class JobDiscoveryScheduler {
    private static final Logger log = LoggerFactory.getLogger(JobDiscoveryScheduler.class);
    private final JobDiscoveryService discovery;
    private final List<JobSource> sources;

    public JobDiscoveryScheduler(JobDiscoveryService discovery, List<JobSource> sources) {
        this.discovery = discovery;
        this.sources = sources;
    }

    @Scheduled(initialDelayString = "${app.job-discovery.initial-delay-ms:120000}",
            fixedDelayString = "${app.job-discovery.refresh-delay-ms:21600000}")
    public void fetchSources() {
        for (JobSource source : sources) {
            if (!source.enabled() || !discovery.acquireSourceLease(source.key())) continue;
            boolean success = false;
            try {
                int count = discovery.ingest(source.key(), source.fetch());
                log.info("Job source refresh completed: source={}, accepted={}", source.key(), count);
                success = true;
            } catch (RuntimeException ex) {
                // Do not log provider URLs, response bodies, or credential-bearing query parameters.
                log.warn("Job source refresh failed: source={}, exception={}", source.key(), ex.getClass().getSimpleName());
            } finally {
                discovery.releaseSourceLease(source.key(), success);
            }
        }
    }

    @Scheduled(cron = "0 31 3 * * *", zone = "UTC")
    public void expireStaleJobs() {
        int expired = discovery.expireStaleJobs();
        if (expired > 0) log.info("Expired stale discovered jobs: count={}", expired);
    }
}
