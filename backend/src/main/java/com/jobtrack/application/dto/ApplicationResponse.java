package com.jobtrack.application.dto;

import com.jobtrack.application.entity.ApplicationStatus;
import com.jobtrack.application.entity.ApplicationSource;
import com.jobtrack.application.entity.JobApplication;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record ApplicationResponse(
        Long id, String company, String roleTitle, ApplicationStatus status, String jobUrl, String location,
        Integer salaryMin, Integer salaryMax, LocalDate appliedDate, LocalDate nextFollowUpDate, String notes,
        List<String> tags, ApplicationSource source, Instant createdAt, Instant updatedAt, Instant archivedAt) {

    public static ApplicationResponse from(JobApplication a, List<String> tags) {
        return new ApplicationResponse(a.getId(), a.getCompany(), a.getRoleTitle(), a.getStatus(), a.getJobUrl(),
                a.getLocation(), a.getSalaryMin(), a.getSalaryMax(), a.getAppliedDate(), a.getNextFollowUpDate(),
                a.getNotes(), List.copyOf(tags), a.getSource(), a.getCreatedAt(), a.getUpdatedAt(), a.getArchivedAt());
    }
}
