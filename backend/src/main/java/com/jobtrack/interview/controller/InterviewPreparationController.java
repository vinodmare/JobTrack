package com.jobtrack.interview.controller;

import com.jobtrack.interview.dto.AnswerSubmissionRequest;
import com.jobtrack.interview.dto.InterviewPreparationResponse;
import com.jobtrack.interview.dto.MockInterviewSessionResponse;
import com.jobtrack.interview.service.InterviewPreparationService;
import com.jobtrack.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class InterviewPreparationController {
    private final InterviewPreparationService preparation;
    public InterviewPreparationController(InterviewPreparationService preparation) { this.preparation = preparation; }

    @Operation(summary = "Generate role-specific interview preparation", description = "Uses the caller's active application and primary resume. Personal contact details are stripped before the optional AI provider call. Repeated identical requests reuse the saved report.")
    @ApiResponse(responseCode = "201", description = "Question set and grounded practice material", content = @Content(examples = @ExampleObject(value = "{\"id\":12,\"applicationId\":7,\"promptVersion\":\"interview-preparation-v1\",\"cached\":false,\"report\":{\"questions\":[{\"category\":\"Technical\",\"question\":\"How would you design a Spring Boot API?\",\"sampleAnswer\":\"...\",\"resumeEvidence\":\"...\",\"rubric\":[\"Validation\"]}],\"companyTalkingPoints\":[],\"questionsToAsk\":[]}}")))
    @ApiResponse(responseCode = "404", description = "Application is missing or belongs to another user")
    @PostMapping("/api/applications/{id}/interview-prep")
    @ResponseStatus(HttpStatus.CREATED)
    public InterviewPreparationResponse prepare(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) {
        return preparation.prepare(user.id(), id);
    }

    @Operation(summary = "List preparation history for an application")
    @ApiResponse(responseCode = "404", description = "Application is missing or belongs to another user")
    @GetMapping("/api/applications/{id}/interview-prep")
    public List<InterviewPreparationResponse> history(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) {
        return preparation.history(user.id(), id);
    }

    @Operation(summary = "Start a mock interview session", description = "Starts a private practice session linked to a caller-owned preparation report.")
    @ApiResponse(responseCode = "201", description = "Open mock-interview session")
    @ApiResponse(responseCode = "404", description = "Preparation is missing or belongs to another user")
    @PostMapping("/api/interview-prep/{preparationId}/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    public MockInterviewSessionResponse start(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long preparationId) {
        return preparation.startSession(user.id(), preparationId);
    }

    @Operation(summary = "Read a mock interview session", description = "Returns this user's session answers and feedback only.")
    @ApiResponse(responseCode = "404", description = "Session is missing or belongs to another user")
    @GetMapping("/api/interview-prep/sessions/{sessionId}")
    public MockInterviewSessionResponse session(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long sessionId) {
        return preparation.session(user.id(), sessionId);
    }

    @Operation(summary = "Submit one mock interview answer", description = "Evaluates an answer against the stored rubric, persists a score, and completes the session after all questions are answered.")
    @ApiResponse(responseCode = "200", description = "Updated mock-interview session")
    @ApiResponse(responseCode = "404", description = "Session is missing or belongs to another user")
    @PostMapping("/api/interview-prep/sessions/{sessionId}/answers")
    public MockInterviewSessionResponse answer(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long sessionId,
                                               @Valid @RequestBody AnswerSubmissionRequest request) {
        return preparation.answer(user.id(), sessionId, request);
    }
}
