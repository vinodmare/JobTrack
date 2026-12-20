package com.jobtrack.jobs.dto;

public record JobSourceResponse(String key, String name, boolean enabled, boolean credentialsRequired,
                                String attributionUrl) { }
