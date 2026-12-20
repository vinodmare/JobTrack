package com.jobtrack.jobs.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class JobWorkArrangementTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void recognizesExplicitAndDescriptiveHybridListings() throws Exception {
        assertThat(JobWorkArrangement.from(mapper.readTree("{\"job_is_hybrid\":true}"))).isEqualTo("HYBRID");
        assertThat(JobWorkArrangement.from(mapper.readTree("{\"work_arrangement\":\"hybrid\"}"))).isEqualTo("HYBRID");
        assertThat(JobWorkArrangement.from(mapper.readTree("{\"job_description\":\"This is a hybrid work schedule.\"}")))
                .isEqualTo("HYBRID");
    }

    @Test
    void distinguishesRemoteAndOnsiteListings() throws Exception {
        assertThat(JobWorkArrangement.from(mapper.readTree("{\"job_is_remote\":true}"))).isEqualTo("REMOTE");
        assertThat(JobWorkArrangement.from(mapper.readTree("{\"job_is_remote\":false}"))).isEqualTo("ONSITE");
    }
}
