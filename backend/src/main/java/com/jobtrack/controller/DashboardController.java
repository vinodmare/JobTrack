package com.jobtrack.controller;

import com.jobtrack.dto.UpcomingInterviewResponse;
import com.jobtrack.security.AuthenticatedUser;
import com.jobtrack.service.InterviewService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final InterviewService interviews;

    public DashboardController(InterviewService interviews) {
        this.interviews = interviews;
    }

    @GetMapping("/upcoming-interviews")
    public List<UpcomingInterviewResponse> upcomingInterviews(@AuthenticationPrincipal AuthenticatedUser user) {
        return interviews.upcoming(user.id());
    }
}
