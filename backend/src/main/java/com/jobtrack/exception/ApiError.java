package com.jobtrack.exception;

import java.time.Instant;
import java.util.List;

/** The single error shape returned by every failing request. */
public record ApiError(Instant timestamp, int status, String message, List<FieldError> fieldErrors) {

    public record FieldError(String field, String message) { }

    public static ApiError of(int status, String message) {
        return new ApiError(Instant.now(), status, message, List.of());
    }

    public static ApiError of(int status, String message, List<FieldError> fieldErrors) {
        return new ApiError(Instant.now(), status, message, fieldErrors);
    }
}
