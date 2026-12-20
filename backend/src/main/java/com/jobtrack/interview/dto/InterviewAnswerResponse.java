package com.jobtrack.interview.dto;

import java.time.Instant;

public record InterviewAnswerResponse(int questionIndex, String question, String answer, int score,
                                      InterviewAnswerFeedback feedback, Instant createdAt) { }
