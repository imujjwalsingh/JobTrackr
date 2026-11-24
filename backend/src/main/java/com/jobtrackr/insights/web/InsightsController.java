package com.jobtrackr.insights.web;

import com.jobtrackr.common.security.CurrentUserId;
import com.jobtrackr.insights.service.InsightsService;
import com.jobtrackr.insights.web.dto.InsightsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Insights")
@RestController
@RequestMapping("/api/v1/insights")
public class InsightsController {

    private final InsightsService service;

    public InsightsController(InsightsService service) {
        this.service = service;
    }

    @Operation(summary = "Response rate by source, callbacks per resume version, most-demanded skills, funnel")
    @GetMapping
    public InsightsResponse dashboard(@CurrentUserId UUID userId) {
        return service.dashboard(userId);
    }
}
