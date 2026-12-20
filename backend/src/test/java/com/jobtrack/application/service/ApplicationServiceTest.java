package com.jobtrack.application.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jobtrack.application.dto.ApplicationRequest;
import com.jobtrack.application.entity.ApplicationStatus;
import com.jobtrack.application.entity.JobApplication;
import com.jobtrack.application.repository.ApplicationStatusHistoryRepository;
import com.jobtrack.application.repository.ApplicationTagRepository;
import com.jobtrack.application.repository.JobApplicationRepository;
import com.jobtrack.exception.BadRequestException;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ApplicationServiceTest {

    @Test
    void updateRejectsFollowUpBeforeAppliedDateWithoutWriting() {
        JobApplicationRepository applications = mock(JobApplicationRepository.class);
        ApplicationStatusHistoryRepository history = mock(ApplicationStatusHistoryRepository.class);
        ApplicationTagRepository tags = mock(ApplicationTagRepository.class);
        JobApplication existing = new JobApplication(7L);
        when(applications.findByIdAndUserIdAndArchivedAtIsNull(12L, 7L)).thenReturn(Optional.of(existing));
        ApplicationService service = new ApplicationService(applications, history, tags,
                mock(com.jobtrack.analytics.service.AnalyticsCache.class));
        ApplicationRequest request = new ApplicationRequest("Acme", "Developer", ApplicationStatus.APPLIED,
                null, null, null, null, LocalDate.parse("2026-03-10"), LocalDate.parse("2026-03-09"),
                null, null, null);

        assertThatThrownBy(() -> service.update(7L, 12L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("nextFollowUpDate must be on or after appliedDate");
        verify(applications, never()).save(existing);
        verify(history, never()).save(org.mockito.ArgumentMatchers.any());
    }
}
