package com.jobtrack.jobs.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record SavedSearchRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 200) String keywords,
        @Size(max = 150) String location,
        Boolean remote,
        @PositiveOrZero Integer minSalary,
        @NotNull SavedSearchFrequency frequency) { }
