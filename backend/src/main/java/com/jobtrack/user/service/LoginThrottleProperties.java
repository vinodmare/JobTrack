package com.jobtrack.user.service;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.auth.login")
public record LoginThrottleProperties(@Min(1) int maxAttempts, @Min(1) long windowMinutes) { }
