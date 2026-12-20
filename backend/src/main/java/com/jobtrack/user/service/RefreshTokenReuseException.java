package com.jobtrack.user.service;

import com.jobtrack.exception.UnauthorizedException;

public class RefreshTokenReuseException extends UnauthorizedException {
    public RefreshTokenReuseException() { super("Refresh token reuse detected. Sign in again."); }
}
