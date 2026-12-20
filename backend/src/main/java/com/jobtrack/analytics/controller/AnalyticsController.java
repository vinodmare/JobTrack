package com.jobtrack.analytics.controller;

import com.jobtrack.analytics.dto.AnalyticsResponse;
import com.jobtrack.analytics.service.AnalyticsService;
import com.jobtrack.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {
    private final AnalyticsService analytics;
    public AnalyticsController(AnalyticsService analytics) { this.analytics = analytics; }

    @Operation(summary = "Read the caller's application analytics", description = "Returns funnel conversion, time in status, source effectiveness, weekly application velocity, and skill gaps from primary-resume matches. Results are private to the signed-in account.")
    @ApiResponse(responseCode = "200", description = "Analytics dashboard", content = @Content(examples = @ExampleObject(value = "{\"funnel\":{\"applied\":10,\"screening\":5,\"interview\":3,\"offers\":1,\"responseRatePercent\":50},\"timeInStage\":[],\"sourceEffectiveness\":[],\"weeklyVelocity\":[],\"skillGaps\":[]}")))
    @GetMapping
    public AnalyticsResponse dashboard(@AuthenticationPrincipal AuthenticatedUser user) { return analytics.dashboard(user.id()); }
}
