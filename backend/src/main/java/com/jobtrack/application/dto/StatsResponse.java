package com.jobtrack.application.dto;

import com.jobtrack.application.entity.ApplicationStatus;
import java.util.Map;

/** byStatus always contains every status, with 0 for statuses that have no applications. */
public record StatsResponse(long total, Map<ApplicationStatus, Long> byStatus) { }
