package com.jobtrackr.resume.web;

import com.jobtrackr.common.error.BadRequestException;
import com.jobtrackr.common.security.CurrentUserId;
import com.jobtrackr.resume.service.ResumeService;
import com.jobtrackr.resume.web.dto.CreateResumeRequest;
import com.jobtrackr.resume.web.dto.ResumeResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Resumes")
@RestController
@RequestMapping("/api/v1/resumes")
public class ResumeController {

    private final ResumeService service;

    public ResumeController(ResumeService service) {
        this.service = service;
    }

    @Operation(summary = "Upload a LaTeX (.tex) resume; it is parsed into chunks and embedded asynchronously")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResumeResponse> upload(@CurrentUserId UUID userId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "name", required = false) String name) throws IOException {
        String fileName = file.getOriginalFilename() == null ? "resume.tex" : file.getOriginalFilename();
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".tex")) {
            throw new BadRequestException("UNSUPPORTED_FORMAT", "Only LaTeX .tex files are supported for now");
        }
        String content = decodeUtf8(file.getBytes());
        String resumeName = name == null || name.isBlank() ? fileName.substring(0, fileName.length() - 4) : name;
        return created(service.create(userId, resumeName, content));
    }

    @Operation(summary = "Create a resume from pasted LaTeX source")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ResumeResponse> create(@CurrentUserId UUID userId,
            @Valid @RequestBody CreateResumeRequest request) {
        return created(service.create(userId, request.name(), request.content()));
    }

    @GetMapping
    public List<ResumeResponse> list(@CurrentUserId UUID userId) {
        return service.list(userId);
    }

    @GetMapping("/{id}")
    public ResumeResponse get(@CurrentUserId UUID userId, @PathVariable UUID id) {
        return service.get(userId, id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@CurrentUserId UUID userId, @PathVariable UUID id) {
        service.delete(userId, id);
    }

    private static ResponseEntity<ResumeResponse> created(ResumeResponse response) {
        return ResponseEntity.created(URI.create("/api/v1/resumes/" + response.id())).body(response);
    }

    private static String decodeUtf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            throw new BadRequestException("INVALID_ENCODING", "The file must be UTF-8 encoded text");
        }
    }
}
