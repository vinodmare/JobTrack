package com.jobtrack.jobs.controller;

import com.jobtrack.application.dto.ApplicationResponse;
import com.jobtrack.application.dto.PageResponse;
import com.jobtrack.jobs.dto.DiscoveredJobResponse;
import com.jobtrack.jobs.dto.JobSourceResponse;
import com.jobtrack.jobs.service.JobDiscoveryService;
import com.jobtrack.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/jobs")
public class JobDiscoveryController {
    private final JobDiscoveryService service;
    public JobDiscoveryController(JobDiscoveryService service) { this.service = service; }

    @Operation(summary = "Search discovered job listings", description = "Returns active listings from enabled, attributed sources, excluding jobs dismissed or already tracked by the signed-in user.")
    @ApiResponse(responseCode = "200", description = "Page of discovered jobs", content = @Content(examples = @ExampleObject(value = "{\"content\":[],\"page\":0,\"size\":20,\"totalElements\":0,\"totalPages\":0}")))
    @GetMapping
    public PageResponse<DiscoveredJobResponse> search(@AuthenticationPrincipal AuthenticatedUser user,
                                                       @RequestParam(required = false) String q,
                                                       @RequestParam(required = false) String location,
                                                       @RequestParam(required = false) Boolean remote,
                                                       @RequestParam(required = false) Integer minSalary,
                                                       @RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return service.search(user.id(), q, location, remote, minSalary, page, size);
    }

    @Operation(summary = "List job sources", description = "Shows which legal job feeds are configured and their required attribution.")
    @ApiResponse(responseCode = "200", description = "Source configuration", content = @Content(examples = @ExampleObject(value = "[{\"key\":\"ARBEITNOW\",\"name\":\"Arbeitnow\",\"enabled\":false,\"credentialsRequired\":false,\"attributionUrl\":\"https://www.arbeitnow.com/\"}]")))
    @GetMapping("/sources")
    public List<JobSourceResponse> sources() { return service.sourceStatus(); }

    @Operation(summary = "Track a discovered job", description = "Creates a WISHLIST application with DISCOVERED source and records the signed-in user's tracking state.")
    @ApiResponse(responseCode = "201", description = "Application created", content = @Content(examples = @ExampleObject(value = "{\"id\":24,\"company\":\"Acme\",\"roleTitle\":\"Backend Engineer\",\"status\":\"WISHLIST\",\"source\":\"DISCOVERED\"}")))
    @ApiResponse(responseCode = "404", description = "Job is not active or does not exist")
    @ApiResponse(responseCode = "409", description = "Job is already tracked")
    @PostMapping("/{id}/track")
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationResponse track(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) {
        return service.track(user.id(), id);
    }

    @Operation(summary = "Dismiss a discovered job", description = "Hides this listing from browse results for the signed-in user only.")
    @ApiResponse(responseCode = "204", description = "Listing dismissed")
    @ApiResponse(responseCode = "404", description = "Job is not active or does not exist")
    @PostMapping("/{id}/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismiss(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) {
        service.dismiss(user.id(), id);
    }
}
