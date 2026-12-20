package com.jobtrack.jobs.controller;

import com.jobtrack.application.dto.ApplicationResponse;
import com.jobtrack.jobs.dto.JSearchJob;
import com.jobtrack.jobs.dto.JSearchPageResponse;
import com.jobtrack.jobs.dto.JSearchTrackRequest;
import com.jobtrack.jobs.service.JSearchService;
import com.jobtrack.jobs.service.JobDiscoveryService;
import com.jobtrack.security.AuthenticatedUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/jobs")
@Validated
public class JSearchController {
    private static final Set<String> EMPLOYMENT_TYPES = Set.of("FULLTIME", "PARTTIME", "CONTRACTOR", "INTERN");
    private static final Set<String> DATE_FILTERS = Set.of("today", "3days", "week", "month");
    private final JSearchService service;
    private final JobDiscoveryService discovery;

    public JSearchController(JSearchService service, JobDiscoveryService discovery) {
        this.service = service;
        this.discovery = discovery;
    }

    @GetMapping("/search")
    public JSearchPageResponse search(@AuthenticationPrincipal AuthenticatedUser user,
                                      @RequestParam @Size(min = 2, max = 120) String q,
                                      @RequestParam(required = false) @Size(max = 120) String location,
                                      @RequestParam(required = false) Boolean remote,
                                      @RequestParam(required = false) String workArrangement,
                                      @RequestParam(required = false) String employmentType,
                                      @RequestParam(required = false) String datePosted,
                                      @RequestParam(required = false) @Min(0) Integer minSalary,
                                      @RequestParam(required = false) @Min(0) Integer maxSalary,
                                      @RequestParam(required = false) @Size(max = 120) String company,
                                      @RequestParam(required = false) String experienceLevel,
                                      @RequestParam(required = false) @Pattern(regexp = "(?i)[a-z]{2}") String country,
                                      @RequestParam(required = false) @Size(max = 4096) String cursor,
                                      @RequestParam(defaultValue = "1") @Min(1) @Max(10) int page) {
        String employment = normalizeAllowed(employmentType, EMPLOYMENT_TYPES, "employmentType");
        String posted = normalizeAllowed(datePosted, DATE_FILTERS, "datePosted");
        String experience = normalizeAllowed(experienceLevel, Set.of("NO_EXPERIENCE", "UNDER_3_YEARS", "OVER_3_YEARS"), "experienceLevel");
        String arrangement = normalizeAllowed(workArrangement, Set.of("REMOTE", "ONSITE", "HYBRID"), "workArrangement");
        if (arrangement == null && remote != null) arrangement = remote ? "REMOTE" : "ONSITE";
        if (arrangement != null && remote != null && remote != arrangement.equals("REMOTE"))
            throw new com.jobtrack.exception.BadRequestException("remote and workArrangement filters conflict", "workArrangement");
        if (page > 1 && (cursor == null || cursor.isBlank()))
            throw new com.jobtrack.exception.BadRequestException("cursor is required for pages after the first", "cursor");
        if (maxSalary != null && minSalary != null && maxSalary < minSalary)
            throw new com.jobtrack.exception.BadRequestException("maxSalary must be greater than or equal to minSalary", "maxSalary");
        return service.search(user.id(), q, location, arrangement, employment, posted, minSalary, maxSalary,
                company, experience, country, cursor, page);
    }

    @GetMapping("/job-details")
    public JSearchJob details(@AuthenticationPrincipal AuthenticatedUser user,
                              @RequestParam(name = "job_id") @Size(min = 1, max = 255) @Pattern(regexp = "[A-Za-z0-9_-]+") String jobId,
                              @RequestParam(required = false) @Pattern(regexp = "(?i)[a-z]{2}") String country) {
        return service.jobDetails(user.id(), jobId, country);
    }

    @PostMapping("/search/track")
    public ApplicationResponse track(@AuthenticationPrincipal AuthenticatedUser user,
                                     @Valid @RequestBody JSearchTrackRequest request) {
        return discovery.trackExternal(user.id(), service.prepareTracking(user.id(), request.jobId(), request.country()));
    }

    private static String normalizeAllowed(String value, Set<String> allowed, String field) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim().toUpperCase(java.util.Locale.ROOT);
        boolean valid = allowed.stream().anyMatch(option -> option.equalsIgnoreCase(normalized));
        if (!valid) throw new com.jobtrack.exception.BadRequestException("Invalid " + field, field);
        return normalized;
    }
}
