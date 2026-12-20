package com.jobtrack.jobs.service;

import org.springframework.http.HttpStatus;

public class JobSearchUnavailableException extends RuntimeException {
    private final HttpStatus status;

    public JobSearchUnavailableException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() { return status; }
}
