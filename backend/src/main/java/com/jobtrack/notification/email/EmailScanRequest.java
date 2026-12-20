package com.jobtrack.notification.email;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EmailScanRequest(@NotBlank @Size(max = 250) String subject,
                               @Size(max = 255) String sender,
                               @NotBlank @Size(max = 20000) String body) { }
