package com.jobtrack.jobs.dto;

import java.time.Instant;
import java.util.List;

public record JSearchJob(String externalId, String title, String company, String location, boolean remote,
                         String employmentType, Integer salaryMin, Integer salaryMax, String salaryCurrency,
                         String description, String applyUrl, String logoUrl, String publisher,
                         Instant postedAt, List<String> highlights, Integer matchPercent,
                         String workArrangement) { }
