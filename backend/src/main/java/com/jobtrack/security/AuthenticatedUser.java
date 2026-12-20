package com.jobtrack.security;

/** Principal placed in the SecurityContext after a valid access token. */
public record AuthenticatedUser(Long id, String email) { }
