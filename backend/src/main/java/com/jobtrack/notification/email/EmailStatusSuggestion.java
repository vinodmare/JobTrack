package com.jobtrack.notification.email;

import com.jobtrack.application.entity.ApplicationStatus;
import java.time.Instant;

public record EmailStatusSuggestion(long id, long applicationId, String company,
                                    ApplicationStatus suggestedStatus, String ruleReason, Instant createdAt) { }
