package com.jobtrack.application.service;

import com.jobtrack.application.dto.ApplicationResponse;

/** Public boundary used by the interview feature to enforce ownership of the parent application. */
public interface ApplicationAccess {
    void requireOwnedActiveApplication(Long userId, Long applicationId);

    ApplicationResponse createDiscoveredApplication(Long userId, String company, String roleTitle, String jobUrl,
                                                    String location, Integer salaryMin, Integer salaryMax);
}
