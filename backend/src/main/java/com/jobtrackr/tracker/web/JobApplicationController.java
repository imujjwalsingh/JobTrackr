package com.jobtrackr.tracker.web;

import com.jobtrackr.common.security.CurrentUserId;
import com.jobtrackr.common.web.PageResponse;
import com.jobtrackr.tracker.domain.ApplicationSource;
import com.jobtrackr.tracker.domain.Stage;
import com.jobtrackr.tracker.service.JobApplicationService;
import com.jobtrackr.tracker.web.dto.BoardColumn;
import com.jobtrackr.tracker.web.dto.ChangeStageRequest;
import com.jobtrackr.tracker.web.dto.JobApplicationRequest;
import com.jobtrackr.tracker.web.dto.JobApplicationResponse;
import com.jobtrackr.tracker.web.dto.StageHistoryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Applications")
@RestController
@RequestMapping("/api/v1/applications")
public class JobApplicationController {

    private final JobApplicationService service;

    public JobApplicationController(JobApplicationService service) {
        this.service = service;
    }

    @Operation(summary = "Track a new application (defaults to WISHLIST)")
    @PostMapping
    public ResponseEntity<JobApplicationResponse> create(@CurrentUserId UUID userId,
            @Valid @RequestBody JobApplicationRequest request) {
        JobApplicationResponse created = service.create(userId, request);
        return ResponseEntity.created(URI.create("/api/v1/applications/" + created.id())).body(created);
    }

    @Operation(summary = "Search applications with optional filters")
    @GetMapping
    public PageResponse<JobApplicationResponse> search(@CurrentUserId UUID userId,
            @RequestParam(required = false) Stage stage,
            @RequestParam(required = false) ApplicationSource source,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.search(userId, stage, source, q, pageable);
    }

    @Operation(summary = "Kanban board: every application grouped by stage")
    @GetMapping("/board")
    public List<BoardColumn> board(@CurrentUserId UUID userId) {
        return service.board(userId);
    }

    @GetMapping("/{id}")
    public JobApplicationResponse get(@CurrentUserId UUID userId, @PathVariable UUID id) {
        return service.get(userId, id);
    }

    @Operation(summary = "Update details; send back the 'version' you read (409 if it changed meanwhile)")
    @PutMapping("/{id}")
    public JobApplicationResponse update(@CurrentUserId UUID userId, @PathVariable UUID id,
            @Valid @RequestBody JobApplicationRequest request) {
        return service.update(userId, id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@CurrentUserId UUID userId, @PathVariable UUID id) {
        service.delete(userId, id);
    }

    @Operation(summary = "Move to another stage (validated against the stage state machine; 409 if not allowed)")
    @PostMapping("/{id}/stage")
    public JobApplicationResponse changeStage(@CurrentUserId UUID userId, @PathVariable UUID id,
            @Valid @RequestBody ChangeStageRequest request) {
        return service.changeStage(userId, id, request);
    }

    @Operation(summary = "Timeline of stage changes")
    @GetMapping("/{id}/history")
    public List<StageHistoryResponse> history(@CurrentUserId UUID userId, @PathVariable UUID id) {
        return service.history(userId, id);
    }
}
