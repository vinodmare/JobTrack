package com.jobtrack.analytics.dto;

public record SourceEffectiveness(String source, int applications, int responses, int offers, int responseRatePercent) { }
