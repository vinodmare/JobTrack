package com.jobtrack.application.controller;

import com.jobtrack.application.dto.ApplicationRequest;
import com.jobtrack.application.dto.ApplicationResponse;
import com.jobtrack.application.dto.PageResponse;
import com.jobtrack.application.dto.StatsResponse;
import com.jobtrack.application.dto.StatusHistoryResponse;
import com.jobtrack.application.dto.StatusUpdateRequest;
import com.jobtrack.application.entity.ApplicationStatus;
import com.jobtrack.application.service.ApplicationService;
import com.jobtrack.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/applications")
public class ApplicationController {

    private static final MediaType CSV_UTF_8 = new MediaType("text", "csv", StandardCharsets.UTF_8);
    private final ApplicationService service;

    public ApplicationController(ApplicationService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<ApplicationResponse> list(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Parameter(description = "Filter by status") @RequestParam(required = false) ApplicationStatus status,
            @Parameter(description = "Search company or role title (case-insensitive)") @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "field,asc|desc. Fields: company, roleTitle, status, appliedDate, nextFollowUpDate, createdAt, updatedAt, salaryMin")
            @RequestParam(defaultValue = "createdAt,desc") String sort) {
        return service.list(user.id(), status, q, page, size, sort, false);
    }

    @Operation(summary = "List archived applications", description = "Returns only the signed-in user's archived applications.")
    @ApiResponse(responseCode = "200", description = "Page of archived applications",
            content = @Content(examples = @ExampleObject(value = "{\"content\":[],\"page\":0,\"size\":20,\"totalElements\":0,\"totalPages\":0}")))
    @GetMapping("/archived")
    public PageResponse<ApplicationResponse> archived(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(user.id(), null, null, page, size, "updatedAt,desc", true);
    }

    @GetMapping("/stats")
    public StatsResponse stats(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.stats(user.id());
    }

    @Operation(summary = "Export applications as CSV", description = "Downloads the signed-in user's active applications. Formula-leading spreadsheet cells are quoted and prefixed safely.")
    @ApiResponse(responseCode = "200", description = "UTF-8 CSV file",
            content = @Content(mediaType = "text/csv", examples = @ExampleObject(value = "company,roleTitle,status\r\n\"Acme\",\"Engineer\",\"APPLIED\"")))
    @GetMapping(value = "/export.csv", produces = "text/csv")
    public ResponseEntity<String> exportCsv(@AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok().contentType(CSV_UTF_8)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"jobtrack-applications.csv\"")
                .body(service.exportCsv(user.id(), false));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationResponse create(@AuthenticationPrincipal AuthenticatedUser user,
                                      @Valid @RequestBody ApplicationRequest request) {
        return service.create(user.id(), request);
    }

    @GetMapping("/{id}")
    public ApplicationResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        return service.get(user.id(), id);
    }

    @PutMapping("/{id}")
    public ApplicationResponse update(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id,
                                      @Valid @RequestBody ApplicationRequest request) {
        return service.update(user.id(), id, request);
    }

    @PatchMapping("/{id}/status")
    public ApplicationResponse changeStatus(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id,
                                            @Valid @RequestBody StatusUpdateRequest request) {
        return service.changeStatus(user.id(), id, request.status());
    }

    @Operation(summary = "Read the status timeline", description = "Returns this application's recorded status changes, from oldest to newest.")
    @ApiResponse(responseCode = "200", description = "Status history",
            content = @Content(examples = @ExampleObject(value = "[{\"id\":1,\"fromStatus\":null,\"toStatus\":\"WISHLIST\",\"changedAt\":\"2026-12-18T09:00:00Z\"}]")))
    @GetMapping("/{id}/history")
    @ApiResponse(responseCode = "404", description = "Application does not exist or is not owned by the caller")
    public List<StatusHistoryResponse> history(@AuthenticationPrincipal AuthenticatedUser user,
                                               @PathVariable Long id) {
        return service.history(user.id(), id);
    }

    @Operation(summary = "Restore an archived application", description = "Restores only an archived application owned by the signed-in user.")
    @ApiResponse(responseCode = "200", description = "Restored application",
            content = @Content(examples = @ExampleObject(value = "{\"id\":1,\"company\":\"Acme\",\"status\":\"APPLIED\",\"archivedAt\":null}")))
    @PostMapping("/{id}/restore")
    @ApiResponse(responseCode = "404", description = "Archived application does not exist or is not owned by the caller")
    public ApplicationResponse restore(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        return service.restore(user.id(), id);
    }

    @Operation(summary = "Archive an application", description = "Soft-archives the application. Its interviews, tags, and status history stay attached and can be restored later.")
    @ApiResponse(responseCode = "204", description = "Application archived")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archive(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        service.archive(user.id(), id);
    }
}
