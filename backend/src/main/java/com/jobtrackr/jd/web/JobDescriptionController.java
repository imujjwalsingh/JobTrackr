package com.jobtrackr.jd.web;

import com.jobtrackr.common.ratelimit.RateLimited;
import com.jobtrackr.common.security.CurrentUserId;
import com.jobtrackr.common.web.PageResponse;
import com.jobtrackr.jd.service.JobDescriptionService;
import com.jobtrackr.jd.web.dto.ImportJobDescriptionRequest;
import com.jobtrackr.jd.web.dto.JobDescriptionResponse;
import com.jobtrackr.jd.web.dto.JobDescriptionSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Job descriptions")
@RestController
@RequestMapping("/api/v1/job-descriptions")
public class JobDescriptionController {

    private final JobDescriptionService service;

    public JobDescriptionController(JobDescriptionService service) {
        this.service = service;
    }

    @Operation(summary = "Import a JD from pasted text or a URL. Processing is async: poll GET /{id} until READY/FAILED")
    @RateLimited(policy = "ai")
    @PostMapping
    public ResponseEntity<JobDescriptionResponse> importJobDescription(@CurrentUserId UUID userId,
            @Valid @RequestBody ImportJobDescriptionRequest request) {
        JobDescriptionResponse accepted = service.importJobDescription(userId, request);
        return ResponseEntity.accepted()
                .location(URI.create("/api/v1/job-descriptions/" + accepted.id()))
                .body(accepted);
    }

    @GetMapping
    public PageResponse<JobDescriptionSummary> list(@CurrentUserId UUID userId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.list(userId, pageable);
    }

    @GetMapping("/{id}")
    public JobDescriptionResponse get(@CurrentUserId UUID userId, @PathVariable UUID id) {
        return service.get(userId, id);
    }

    @Operation(summary = "Retry a FAILED import")
    @RateLimited(policy = "ai")
    @PostMapping("/{id}/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public JobDescriptionResponse retry(@CurrentUserId UUID userId, @PathVariable UUID id) {
        return service.retry(userId, id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@CurrentUserId UUID userId, @PathVariable UUID id) {
        service.delete(userId, id);
    }
}
