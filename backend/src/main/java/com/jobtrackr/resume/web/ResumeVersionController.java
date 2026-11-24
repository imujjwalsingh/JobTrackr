package com.jobtrackr.resume.web;

import com.jobtrackr.common.security.CurrentUserId;
import com.jobtrackr.resume.service.ResumeService;
import com.jobtrackr.resume.service.ResumeService.ExportedResume;
import com.jobtrackr.resume.web.dto.ResumeVersionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Resumes")
@RestController
@RequestMapping("/api/v1/resume-versions")
public class ResumeVersionController {

    private final ResumeService service;

    public ResumeVersionController(ResumeService service) {
        this.service = service;
    }

    @Operation(summary = "A version with its parsed chunks")
    @GetMapping("/{id}")
    public ResumeVersionResponse get(@CurrentUserId UUID userId, @PathVariable UUID id) {
        return service.getVersion(userId, id);
    }

    @Operation(summary = "Download the version's LaTeX source")
    @GetMapping("/{id}/export")
    public ResponseEntity<String> export(@CurrentUserId UUID userId, @PathVariable UUID id) {
        ExportedResume exported = service.export(userId, id);
        return ResponseEntity.ok()
                .contentType(new MediaType("application", "x-tex", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(exported.fileName()).build().toString())
                .body(exported.content());
    }
}
