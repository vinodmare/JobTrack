package com.jobtrack.user.controller;

import com.jobtrack.user.dto.AuthResponse;
import com.jobtrack.user.dto.LoginRequest;
import com.jobtrack.user.dto.RefreshRequest;
import com.jobtrack.user.dto.RegisterRequest;
import com.jobtrack.user.dto.UserResponse;
import com.jobtrack.user.dto.DeleteAccountRequest;
import com.jobtrack.user.dto.ChangePasswordRequest;
import com.jobtrack.user.dto.PasswordResetRequest;
import com.jobtrack.user.dto.PasswordResetConfirmRequest;
import com.jobtrack.security.AuthenticatedUser;
import com.jobtrack.user.service.AuthService;
import com.jobtrack.user.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordReset;

    public AuthController(AuthService authService, PasswordResetService passwordReset) {
        this.authService = authService;
        this.passwordReset = passwordReset;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request, HttpServletRequest servletRequest) {
        return authService.register(request, servletRequest.getHeader("User-Agent"));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        return authService.login(request, servletRequest.getRemoteAddr(), servletRequest.getHeader("User-Agent"));
    }

    @PostMapping("/password-reset/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestPasswordReset(@Valid @RequestBody PasswordResetRequest request, HttpServletRequest servletRequest) {
        passwordReset.request(request.email(), servletRequest.getRemoteAddr());
    }

    @PostMapping("/password-reset/confirm")
    public AuthResponse confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request,
                                             HttpServletRequest servletRequest) {
        return passwordReset.confirm(request, servletRequest.getRemoteAddr(), servletRequest.getHeader("User-Agent"));
    }

    @PostMapping("/password/change")
    public AuthResponse changePassword(@AuthenticationPrincipal AuthenticatedUser principal,
                                       @Valid @RequestBody ChangePasswordRequest request,
                                       HttpServletRequest servletRequest) {
        return authService.changePassword(principal.id(), request, servletRequest.getHeader("User-Agent"));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate a refresh token", description = "Consumes the current refresh token and returns a new token pair. Reuse of a rotated token revokes its family.")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request);
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AuthenticatedUser principal) {
        return authService.me(principal.id());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Log out this session", description = "Revokes this user's refresh token. The request must also carry a valid access token.")
    @ApiResponse(responseCode = "204", description = "Session revoked")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    public void logout(@AuthenticationPrincipal AuthenticatedUser principal,
                       @io.swagger.v3.oas.annotations.parameters.RequestBody(
                               description = "Refresh token issued to this session",
                               content = @io.swagger.v3.oas.annotations.media.Content(
                                       examples = @io.swagger.v3.oas.annotations.media.ExampleObject(
                                               value = "{\"refreshToken\":\"eyJ...\"}")))
                       @Valid @RequestBody RefreshRequest request) {
        authService.logout(principal.id(), request);
    }

    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Log out all sessions", description = "Revokes every active refresh token belonging to the signed-in user.")
    @ApiResponse(responseCode = "204", description = "All refresh sessions revoked")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    public void logoutAll(@AuthenticationPrincipal AuthenticatedUser principal) {
        authService.logoutAll(principal.id());
    }

    @DeleteMapping("/account")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete the signed-in account", description = "Requires the current password. Resume files are removed and database rows cascade with the user record.")
    @ApiResponse(responseCode = "204", description = "Account and owned data deleted")
    @ApiResponse(responseCode = "401", description = "Password is incorrect or authentication is missing")
    public void deleteAccount(@AuthenticationPrincipal AuthenticatedUser principal,
                              @io.swagger.v3.oas.annotations.parameters.RequestBody(
                                      description = "Confirm the current account password",
                                      content = @io.swagger.v3.oas.annotations.media.Content(
                                              examples = @io.swagger.v3.oas.annotations.media.ExampleObject(
                                                      value = "{\"password\":\"Password123!\"}")))
                              @Valid @RequestBody DeleteAccountRequest request) {
        authService.deleteAccount(principal.id(), request);
    }
}
