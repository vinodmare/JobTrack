package com.jobtrack.resume.analysis.controller;

import com.jobtrack.resume.analysis.dto.ResumeAnalysisRequest;
import com.jobtrack.resume.analysis.dto.ResumeAnalysisResponse;
import com.jobtrack.resume.analysis.service.ResumeAnalysisService;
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
@RequestMapping("/api/resumes/{resumeId}/analysis")
public class ResumeAnalysisController {
    private final ResumeAnalysisService analyses;

    public ResumeAnalysisController(ResumeAnalysisService analyses) { this.analyses = analyses; }

    @Operation(summary = "Analyze a caller-owned resume", description = "Returns a validated score report. Contact details are removed before any configured provider call.")
    @ApiResponse(responseCode = "201", description = "Analysis report saved to history",
            content = @Content(examples = @ExampleObject(value = "{\"id\":42,\"resumeId\":12,\"overallScore\":78,\"subScores\":{\"impact\":76,\"clarity\":82,\"keywords\":73,\"formattingAts\":80,\"structure\":79},\"strengths\":[\"Clear technical focus\"],\"weaknesses\":[\"Add measurable outcomes\"],\"suggestions\":[{\"originalBullet\":\"Built services\",\"rewrittenBullet\":\"Built services with [verified tools] to deliver [verified outcome]\",\"reason\":\"Use only verifiable results\"}],\"missingKeywords\":[\"Docker\"],\"targetRole\":\"Backend Engineer\",\"promptVersion\":\"resume-analysis-v1\",\"model\":\"jobtrack-fake-v1\",\"inputTokens\":0,\"outputTokens\":0,\"latencyMs\":4,\"cached\":false,\"createdAt\":\"2026-12-18T08:00:00Z\"}")))
    @ApiResponse(responseCode = "404", description = "Resume not found for this user")
    @ApiResponse(responseCode = "429", description = "Per-user analysis limit reached")
    @ApiResponse(responseCode = "502", description = "AI provider response was unavailable or invalid")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResumeAnalysisResponse analyze(@AuthenticationPrincipal AuthenticatedUser user,
                                          @PathVariable long resumeId,
                                          @Valid @RequestBody(required = false) ResumeAnalysisRequest request) {
        return analyses.analyze(user.id(), resumeId, request);
    }

    @Operation(summary = "List analysis history for a caller-owned resume")
    @ApiResponse(responseCode = "200", description = "Newest analysis first; each result includes scores and suggestions",
            content = @Content(examples = @ExampleObject(value = "[{\"id\":42,\"resumeId\":12,\"overallScore\":78,\"subScores\":{\"impact\":76,\"clarity\":82,\"keywords\":73,\"formattingAts\":80,\"structure\":79},\"strengths\":[\"Clear technical focus\"],\"weaknesses\":[\"Add measurable outcomes\"],\"suggestions\":[],\"missingKeywords\":[\"Docker\"],\"targetRole\":\"Backend Engineer\",\"promptVersion\":\"resume-analysis-v1\",\"model\":\"jobtrack-fake-v1\",\"inputTokens\":0,\"outputTokens\":0,\"latencyMs\":4,\"cached\":false,\"createdAt\":\"2026-12-18T08:00:00Z\"}]")))
    @ApiResponse(responseCode = "404", description = "Resume not found for this user")
    @GetMapping
    public List<ResumeAnalysisResponse> history(@AuthenticationPrincipal AuthenticatedUser user,
                                                @PathVariable long resumeId) {
        return analyses.history(user.id(), resumeId);
    }
}
