package com.jobtrackr.matcher.web;

import com.jobtrackr.common.ratelimit.RateLimited;
import com.jobtrackr.common.security.CurrentUserId;
import com.jobtrackr.matcher.service.MatchService;
import com.jobtrackr.matcher.web.dto.CreateMatchRequest;
import com.jobtrackr.matcher.web.dto.MatchReportResponse;
import com.jobtrackr.matcher.web.dto.MatchReportSummary;
import com.jobtrackr.matcher.web.dto.SuggestionDecisionRequest;
import com.jobtrackr.matcher.web.dto.SuggestionResponse;
import com.jobtrackr.resume.web.dto.ResumeVersionSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Resume matcher")
@RestController
@RequestMapping("/api/v1/match-reports")
public class MatchReportController {

    private final MatchService service;

    public MatchReportController(MatchService service) {
        this.service = service;
    }

    @Operation(summary = "Match a resume version against a JD (async: poll GET /{id} until DONE/FAILED)")
    @RateLimited(policy = "ai")
    @PostMapping
    public ResponseEntity<MatchReportResponse> create(@CurrentUserId UUID userId,
            @Valid @RequestBody CreateMatchRequest request) {
        MatchReportResponse accepted = service.requestMatch(userId, request);
        return ResponseEntity.accepted().location(URI.create("/api/v1/match-reports/" + accepted.id())).body(accepted);
    }

    @GetMapping
    public List<MatchReportSummary> list(@CurrentUserId UUID userId,
            @RequestParam(required = false) UUID applicationId) {
        return service.list(userId, applicationId);
    }

    @Operation(summary = "Score breakdown, missing/undersold skills, per-requirement evidence and rewrite suggestions")
    @GetMapping("/{id}")
    public MatchReportResponse get(@CurrentUserId UUID userId, @PathVariable UUID id) {
        return service.get(userId, id);
    }

    @Operation(summary = "Accept or reject a rewrite suggestion")
    @PatchMapping("/{id}/suggestions/{suggestionId}")
    public SuggestionResponse decide(@CurrentUserId UUID userId, @PathVariable UUID id,
            @PathVariable UUID suggestionId, @Valid @RequestBody SuggestionDecisionRequest request) {
        return service.decide(userId, id, suggestionId, request.decision());
    }

    @Operation(summary = "Create a new resume version from the accepted suggestions (and link it to the application)")
    @PostMapping("/{id}/tailored-version")
    @ResponseStatus(HttpStatus.CREATED)
    public ResumeVersionSummary tailor(@CurrentUserId UUID userId, @PathVariable UUID id) {
        return service.createTailoredVersion(userId, id);
    }
}
