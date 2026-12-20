package com.jobtrack.career;

import com.jobtrack.career.dto.CareerGuidanceRequest;
import com.jobtrack.career.dto.CareerGuidanceResponse;
import com.jobtrack.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai/career-guidance")
public class CareerGuidanceController {
    private final CareerGuidanceService guidance;

    public CareerGuidanceController(CareerGuidanceService guidance) { this.guidance = guidance; }

    @PostMapping
    public CareerGuidanceResponse generate(@AuthenticationPrincipal AuthenticatedUser user,
                                           @Valid @RequestBody CareerGuidanceRequest request) {
        return guidance.generate(user.id(), request);
    }

    @GetMapping("/history")
    public List<CareerGuidanceResponse> history(@AuthenticationPrincipal AuthenticatedUser user,
                                                @RequestParam long resumeId) {
        return guidance.history(user.id(), resumeId);
    }
}
