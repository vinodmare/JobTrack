package com.jobtrack.resume.controller;

import com.jobtrack.resume.dto.ResumeResponse;
import com.jobtrack.resume.dto.ResumeSummaryResponse;
import com.jobtrack.resume.service.ResumeService;
import com.jobtrack.resume.analysis.dto.ResumeAnalysisRequest;
import com.jobtrack.resume.analysis.dto.ResumeAnalysisResponse;
import com.jobtrack.resume.analysis.service.ResumeAnalysisService;
import com.jobtrack.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/resumes")
@Validated
public class ResumeController {

    private final ResumeService resumes;
    private final ResumeAnalysisService analyses;

    public ResumeController(ResumeService resumes, ResumeAnalysisService analyses) {
        this.resumes = resumes;
        this.analyses = analyses;
    }

    @Operation(summary = "Upload and parse a resume PDF",
            description = "Accepts a PDF up to 5 MB and 10 pages. Encrypted, corrupt, and textless PDFs are rejected. The stored file is private and the returned preview has contact details removed.")
    @ApiResponse(responseCode = "201", description = "Resume parsed and stored",
            content = @Content(examples = @ExampleObject(value = "{\"id\":12,\"originalFilename\":\"resume.pdf\",\"sizeBytes\":12345,\"sha256\":\"...\",\"primary\":true,\"parsed\":{\"skills\":[\"Java\",\"Spring Boot\"],\"estimatedYearsExperience\":4}}")))
    @ApiResponse(responseCode = "400", description = "Invalid or unsupported PDF")
    @PostMapping(consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    public ResumeResponse upload(@AuthenticationPrincipal AuthenticatedUser user,
                                 @Parameter(description = "A text-based PDF or DOCX resume, at most 5 MB", required = true)
                                 @RequestPart("file") MultipartFile file) {
        return resumes.upload(user.id(), file);
    }

    @Operation(summary = "Upload and analyze a resume", description = "Accepts PDF or DOCX up to 5 MB, stores the resume, then returns a saved evidence-based analysis report. Repeated identical content reuses the analysis cache.")
    @PostMapping(value = "/analyze", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    public ResumeAnalysisResponse uploadAndAnalyze(@AuthenticationPrincipal AuthenticatedUser user,
                                                    @RequestPart("file") MultipartFile file,
                                                    @RequestParam(required = false) @Size(max = 160) String targetRole,
                                                    @RequestParam(required = false) @Size(max = 8000) String jobDescription) {
        ResumeResponse saved = resumes.upload(user.id(), file);
        return analyses.analyze(user.id(), saved.id(), new ResumeAnalysisRequest(targetRole, jobDescription));
    }

    @Operation(summary = "List the caller's resumes", description = "Returns metadata and deterministic parsing summaries for the signed-in user.")
    @ApiResponse(responseCode = "200", description = "Caller-owned resumes",
            content = @Content(examples = @ExampleObject(value = "[{\"id\":12,\"originalFilename\":\"resume.pdf\",\"sizeBytes\":12345,\"primary\":true,\"skills\":[\"Java\"]}]")))
    @GetMapping
    public List<ResumeSummaryResponse> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return resumes.list(user.id());
    }

    @Operation(summary = "Read a resume's parsed preview", description = "Only the owning user can read the resume. Contact details are stripped from the preview.")
    @ApiResponse(responseCode = "200", description = "Resume and extracted preview",
            content = @Content(examples = @ExampleObject(value = "{\"id\":12,\"originalFilename\":\"resume.pdf\",\"primary\":true,\"parsed\":{\"sections\":{\"Skills\":[\"Java, Spring Boot\"]},\"skills\":[\"Java\",\"Spring Boot\"],\"estimatedYearsExperience\":4,\"education\":[],\"contactStrippedPreview\":\"Software Engineer\\nSkills\\nJava, Spring Boot\"}}")))
    @ApiResponse(responseCode = "404", description = "Resume not found")
    @GetMapping("/{id}")
    public ResumeResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) {
        return resumes.get(user.id(), id);
    }

    @Operation(summary = "Set a resume as primary", description = "Makes this the signed-in user's only primary resume.")
    @ApiResponse(responseCode = "200", description = "Primary resume updated")
    @ApiResponse(responseCode = "404", description = "Resume not found")
    @PostMapping("/{id}/primary")
    public ResumeResponse setPrimary(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) {
        return resumes.setPrimary(user.id(), id);
    }

    @Operation(summary = "Delete a resume", description = "Deletes the signed-in user's stored PDF and metadata. Deleting the primary resume does not promote another automatically.")
    @ApiResponse(responseCode = "204", description = "Resume deleted")
    @ApiResponse(responseCode = "404", description = "Resume not found")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long id) {
        resumes.delete(user.id(), id);
    }
}
