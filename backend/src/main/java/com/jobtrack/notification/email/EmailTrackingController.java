package com.jobtrack.notification.email;

import com.jobtrack.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/email")
public class EmailTrackingController {
    private final EmailTrackingService tracking;

    public EmailTrackingController(EmailTrackingService tracking) { this.tracking = tracking; }

    @Operation(summary = "Start Gmail read-only consent", description = "Returns a Google OAuth URL requesting only gmail.readonly. The signed-in user initiates consent; tokens are encrypted at rest.")
    @ApiResponse(responseCode = "200", description = "Consent URL", content = @Content(examples = @ExampleObject(value = "{\"authorizationUrl\":\"https://accounts.google.com/o/oauth2/v2/auth?...\"}")))
    @PostMapping("/gmail/connect")
    public GmailConnectResponse connect(@AuthenticationPrincipal AuthenticatedUser user) { return tracking.connect(user.id()); }

    @Operation(summary = "Complete Gmail OAuth", description = "Google redirects here after consent. The one-use state is verified and the returned access/refresh tokens are encrypted.")
    @ApiResponse(responseCode = "200", description = "Gmail linked")
    @GetMapping("/gmail/callback")
    public GmailConnectionStatus callback(@RequestParam(required = false) String code,
                                          @RequestParam(required = false) String state) {
        return tracking.callback(code, state);
    }

    @Operation(summary = "Read Gmail connection state")
    @GetMapping("/gmail")
    public GmailConnectionStatus status(@AuthenticationPrincipal AuthenticatedUser user) { return tracking.status(user.id()); }

    @Operation(summary = "Disconnect Gmail", description = "Deletes encrypted OAuth tokens and stops polling. Previously created suggestions remain for review.")
    @DeleteMapping("/gmail")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disconnect(@AuthenticationPrincipal AuthenticatedUser user) { tracking.disconnect(user.id()); }

    @Operation(summary = "Paste an email for rule-based classification", description = "The email is processed in memory and never stored. A status suggestion is created only when one active application matches; the user must confirm it.")
    @ApiResponse(responseCode = "201", description = "Pending suggestion", content = @Content(examples = @ExampleObject(value = "{\"id\":17,\"applicationId\":9,\"company\":\"Acme\",\"suggestedStatus\":\"INTERVIEW\",\"ruleReason\":\"Rule matched the interview signal; confirm before updating the application.\"}")))
    @ApiResponse(responseCode = "400", description = "No status signal or no unique matching application")
    @PostMapping("/suggestions/scan")
    @ResponseStatus(HttpStatus.CREATED)
    public EmailStatusSuggestion scan(@AuthenticationPrincipal AuthenticatedUser user,
                                      @Valid @RequestBody EmailScanRequest request) {
        return tracking.scanPasted(user.id(), request);
    }

    @Operation(summary = "List pending email status suggestions", description = "Only suggestions for the signed-in user are returned.")
    @GetMapping("/suggestions")
    public List<EmailStatusSuggestion> pending(@AuthenticationPrincipal AuthenticatedUser user) { return tracking.pending(user.id()); }

    @Operation(summary = "Confirm a suggested application status", description = "Applies the proposed status and records the usual status history entry.")
    @ApiResponse(responseCode = "404", description = "Suggestion is missing, resolved, or belongs to another user")
    @PostMapping("/suggestions/{id}/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void accept(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) { tracking.accept(user.id(), id); }

    @Operation(summary = "Dismiss a suggested application status")
    @ApiResponse(responseCode = "404", description = "Suggestion is missing, resolved, or belongs to another user")
    @PostMapping("/suggestions/{id}/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismiss(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) { tracking.dismiss(user.id(), id); }
}
