package com.jobtrack.jobs.dto;

import java.time.Instant;

public record SavedSearchResponse(long id, String name, String keywords, String location, Boolean remote,
                                  Integer minSalary, SavedSearchFrequency frequency,
                                  Instant createdAt, Instant updatedAt) { }
