package com.jobtrack.application.dto;

import com.jobtrack.application.entity.ApplicationStatus;
import com.jobtrack.application.entity.ApplicationStatusHistory;
import java.time.Instant;

public record StatusHistoryResponse(Long id, ApplicationStatus fromStatus, ApplicationStatus toStatus,
                                    Instant changedAt) {
    public static StatusHistoryResponse from(ApplicationStatusHistory history) {
        return new StatusHistoryResponse(history.getId(), history.getFromStatus(), history.getToStatus(),
                history.getChangedAt());
    }
}
