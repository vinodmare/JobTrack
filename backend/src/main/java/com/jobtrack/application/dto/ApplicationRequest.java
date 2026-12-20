package com.jobtrack.application.dto;

import com.jobtrack.application.entity.ApplicationStatus;
import com.jobtrack.application.entity.ApplicationSource;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public record ApplicationRequest(
        @NotBlank @Size(max = 150) String company,
        @NotBlank @Size(max = 150) String roleTitle,
        @NotNull ApplicationStatus status,
        @Size(max = 500) @Pattern(regexp = "^$|^https?://\\S+$", message = "must be an http(s) URL") String jobUrl,
        @Size(max = 150) String location,
        @PositiveOrZero Integer salaryMin,
        @PositiveOrZero Integer salaryMax,
        LocalDate appliedDate,
        LocalDate nextFollowUpDate,
        @Size(max = 2000) String notes,
        @Size(max = 20) List<@NotBlank @Size(max = 40) String> tags,
        ApplicationSource source) { }
