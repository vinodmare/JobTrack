package com.jobtrack.exception;

import java.util.List;

public class BadRequestException extends RuntimeException {
    private final List<ApiError.FieldError> fieldErrors;

    public BadRequestException(String message) {
        super(message);
        this.fieldErrors = List.of();
    }

    public BadRequestException(String message, String field) {
        super(message);
        this.fieldErrors = List.of(new ApiError.FieldError(field, message));
    }

    public List<ApiError.FieldError> getFieldErrors() { return fieldErrors; }
}
