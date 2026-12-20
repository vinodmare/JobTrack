package com.jobtrack.notification.digest;

import com.jobtrack.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notifications;
    public NotificationController(NotificationService notifications) { this.notifications = notifications; }

    @Operation(summary = "Read notification preferences", description = "Email digests are disabled until the user opts in.")
    @GetMapping("/preferences")
    public NotificationPreferencesResponse get(@AuthenticationPrincipal AuthenticatedUser user) { return notifications.preferences(user.id()); }

    @Operation(summary = "Update notification preferences", description = "Controls follow-up, interview, weekly, and strong-match emails. Sending also requires server-side SMTP configuration.")
    @ApiResponse(responseCode = "200", description = "Saved preferences", content = @Content(examples = @ExampleObject(value = "{\"digestEnabled\":true,\"followUpReminders\":true,\"interviewReminders\":true,\"weeklySummary\":false,\"strongMatches\":true}")))
    @PutMapping("/preferences")
    public NotificationPreferencesResponse put(@AuthenticationPrincipal AuthenticatedUser user,
                                                @Valid @RequestBody NotificationPreferencesRequest request) {
        return notifications.update(user.id(), request);
    }

    @Operation(summary = "Unsubscribe from email digests", description = "Verifies a signed, account-specific link and disables future digests without requiring sign-in.")
    @ApiResponse(responseCode = "200", description = "Digest preference disabled")
    @GetMapping("/unsubscribe")
    public ResponseEntity<String> unsubscribe(@RequestParam String token) {
        String safeToken = token.replaceAll("[^A-Za-z0-9_.-]", "");
        String page = "<!doctype html><html><head><title>Unsubscribe from JobTrack</title></head><body>"
                + "<h1>Unsubscribe from JobTrack email digests</h1><form method=\"post\" action=\"/api/notifications/unsubscribe\">"
                + "<input type=\"hidden\" name=\"token\" value=\"" + safeToken + "\"><button type=\"submit\">Confirm unsubscribe</button></form></body></html>";
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML)
                .header("Content-Security-Policy", "default-src 'none'; style-src 'self' 'unsafe-inline'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'")
                .header("X-Content-Type-Options", "nosniff")
                .header("Referrer-Policy", "no-referrer")
                .body(page);
    }

    @Operation(summary = "Confirm email digest unsubscribe")
    @PostMapping("/unsubscribe")
    public String confirmUnsubscribe(@RequestParam String token) { notifications.unsubscribe(token); return "JobTrack email digests are now disabled."; }
}
