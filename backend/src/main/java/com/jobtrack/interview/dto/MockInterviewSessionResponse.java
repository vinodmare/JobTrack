package com.jobtrack.interview.dto;

import java.time.Instant;
import java.util.List;

public record MockInterviewSessionResponse(long id, long preparationId, String status, Instant startedAt,
                                           Instant completedAt, Integer totalScore,
                                           List<InterviewAnswerResponse> answers) { }
