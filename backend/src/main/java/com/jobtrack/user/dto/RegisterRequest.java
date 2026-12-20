package com.jobtrack.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Email @Size(max = 255) String email,
        // 12 characters minimum; AuthService also enforces BCrypt's 72-byte UTF-8 limit.
        @NotBlank @Size(min = 12, max = 72) String password) { }
