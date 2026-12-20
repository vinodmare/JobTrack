package com.jobtrack.interview.service;

public class InterviewPreparationUnavailableException extends RuntimeException {
    public InterviewPreparationUnavailableException(Throwable cause) { super("Interview preparation is temporarily unavailable", cause); }
}
