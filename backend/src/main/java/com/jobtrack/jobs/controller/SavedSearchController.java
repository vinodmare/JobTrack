package com.jobtrack.jobs.controller;

import com.jobtrack.jobs.dto.SavedSearchRequest;
import com.jobtrack.jobs.dto.SavedSearchResponse;
import com.jobtrack.jobs.service.JobDiscoveryService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/saved-searches")
public class SavedSearchController {
    private final JobDiscoveryService service;
    public SavedSearchController(JobDiscoveryService service) { this.service = service; }

    @GetMapping
    @Operation(summary = "List saved searches", description = "Returns only saved searches owned by the signed-in user.")
    @ApiResponse(responseCode = "200", description = "Caller-owned saved searches", content = @Content(examples = @ExampleObject(value = "[{\"id\":7,\"name\":\"Remote Java\",\"keywords\":\"Java\",\"location\":null,\"remote\":true,\"minSalary\":null,\"frequency\":\"NEVER\",\"createdAt\":\"2026-12-18T10:00:00Z\",\"updatedAt\":\"2026-12-18T10:00:00Z\"}]")))
    public List<SavedSearchResponse> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.savedSearches(user.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Save a job search")
    @ApiResponse(responseCode = "201", description = "Saved search created", content = @Content(examples = @ExampleObject(value = "{\"id\":7,\"name\":\"Remote Java\",\"keywords\":\"Java\",\"location\":null,\"remote\":true,\"minSalary\":null,\"frequency\":\"NEVER\",\"createdAt\":\"2026-12-18T10:00:00Z\",\"updatedAt\":\"2026-12-18T10:00:00Z\"}")))
    public SavedSearchResponse create(@AuthenticationPrincipal AuthenticatedUser user,
                                      @Valid @RequestBody SavedSearchRequest request) {
        return service.createSavedSearch(user.id(), request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a saved search", description = "A foreign or missing saved-search id returns 404.")
    @ApiResponse(responseCode = "200", description = "Updated saved search", content = @Content(examples = @ExampleObject(value = "{\"id\":7,\"name\":\"Remote Java\",\"keywords\":\"Java\",\"location\":null,\"remote\":true,\"minSalary\":null,\"frequency\":\"NEVER\",\"createdAt\":\"2026-12-18T10:00:00Z\",\"updatedAt\":\"2026-12-18T10:15:00Z\"}")))
    @ApiResponse(responseCode = "404", description = "Saved search not found")
    public SavedSearchResponse update(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id,
                                      @Valid @RequestBody SavedSearchRequest request) {
        return service.updateSavedSearch(user.id(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a saved search", description = "A foreign or missing saved-search id returns 404.")
    @ApiResponse(responseCode = "404", description = "Saved search not found")
    public void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) {
        service.deleteSavedSearch(user.id(), id);
    }
}
