package com.jobtrack.matching.service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class JobRecommendationScheduler {
    private final JobRecommendationService recommendations;

    public JobRecommendationScheduler(JobRecommendationService recommendations) {
        this.recommendations = recommendations;
    }

    @Scheduled(cron = "0 0 9 * * *", zone = "UTC")
    public void dispatch() {
        recommendations.dispatchScheduled(LocalDate.now(ZoneOffset.UTC));
    }
}
