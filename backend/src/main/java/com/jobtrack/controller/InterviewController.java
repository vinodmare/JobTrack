package com.jobtrack.controller;

import com.jobtrack.dto.InterviewRequest;
import com.jobtrack.dto.InterviewResponse;
import com.jobtrack.security.AuthenticatedUser;
import com.jobtrack.service.InterviewService;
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
@RequestMapping("/api/applications/{applicationId}/interviews")
public class InterviewController {

    private final InterviewService service;

    public InterviewController(InterviewService service) {
        this.service = service;
    }

    @GetMapping
    public List<InterviewResponse> list(@AuthenticationPrincipal AuthenticatedUser user,
                                        @PathVariable Long applicationId) {
        return service.list(user.id(), applicationId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InterviewResponse create(@AuthenticationPrincipal AuthenticatedUser user,
                                    @PathVariable Long applicationId,
                                    @Valid @RequestBody InterviewRequest request) {
        return service.create(user.id(), applicationId, request);
    }

    @GetMapping("/{id}")
    public InterviewResponse get(@AuthenticationPrincipal AuthenticatedUser user,
                                 @PathVariable Long applicationId, @PathVariable Long id) {
        return service.get(user.id(), applicationId, id);
    }

    @PutMapping("/{id}")
    public InterviewResponse update(@AuthenticationPrincipal AuthenticatedUser user,
                                    @PathVariable Long applicationId, @PathVariable Long id,
                                    @Valid @RequestBody InterviewRequest request) {
        return service.update(user.id(), applicationId, id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser user,
                       @PathVariable Long applicationId, @PathVariable Long id) {
        service.delete(user.id(), applicationId, id);
    }
}
