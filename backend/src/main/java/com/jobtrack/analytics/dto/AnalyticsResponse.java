package com.jobtrack.analytics.dto;

import java.time.Instant;
import java.util.List;

public record AnalyticsResponse(FunnelAnalytics funnel, List<StageDuration> timeInStage,
                               List<SourceEffectiveness> sourceEffectiveness,
                               List<WeeklyVelocity> weeklyVelocity, List<SkillGapTrend> skillGaps,
                               Instant generatedAt) { }
