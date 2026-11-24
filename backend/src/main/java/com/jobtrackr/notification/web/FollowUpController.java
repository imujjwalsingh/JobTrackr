package com.jobtrackr.notification.web;

import com.jobtrackr.common.security.CurrentUserId;
import com.jobtrackr.notification.service.FollowUpService;
import com.jobtrackr.notification.web.dto.FollowUpResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Follow-ups")
@RestController
@RequestMapping("/api/v1/follow-ups")
public class FollowUpController {

    private final FollowUpService service;

    public FollowUpController(FollowUpService service) {
        this.service = service;
    }

    @Operation(summary = "Applications waiting in APPLIED longer than the follow-up threshold (default 7 days)")
    @GetMapping
    public List<FollowUpResponse> due(@CurrentUserId UUID userId) {
        return service.dueFor(userId);
    }
}
