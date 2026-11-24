package com.jobtrackr.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jobtrackr.resume.service.ResumeService;
import com.jobtrackr.resume.web.dto.ResumeVersionSummary;
import com.jobtrackr.support.AbstractIntegrationTest;
import com.jobtrackr.support.Fixtures;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

class ResumeIT extends AbstractIntegrationTest {

    @Autowired
    private ResumeService resumeService;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        token = newUserToken();
    }

    @Test
    void uploadParsesAndEmbedsTheResume() throws Exception {
        String versionId = upload(token);

        awaitReady(versionId);
        mockMvc.perform(as(token, get("/api/v1/resume-versions/" + versionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionNumber").value(1))
                .andExpect(jsonPath("$.label").value("Original"))
                .andExpect(jsonPath("$.chunks[?(@.kind == 'BULLET')]", hasSize(6)))
                .andExpect(jsonPath("$.chunks[?(@.kind == 'SKILLS')]", hasSize(3)));
    }

    @Test
    void exportReturnsTheExactSource() throws Exception {
        String versionId = upload(token);

        MvcResult export = mockMvc.perform(as(token, get("/api/v1/resume-versions/" + versionId + "/export")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        org.hamcrest.Matchers.containsString("backend-resume-v1.tex")))
                .andReturn();
        assertThat(export.getResponse().getContentAsString(StandardCharsets.UTF_8)).isEqualTo(Fixtures.sampleResume());
    }

    @Test
    void derivedVersionChangesOnlyTheReplacedBullet() throws Exception {
        String versionId = upload(token);
        UUID userId = UUID.fromString(read(mockMvc.perform(as(token, get("/api/v1/users/me"))).andReturn(), "$.id"));
        List<String> bulletIds = read(mockMvc.perform(as(token, get("/api/v1/resume-versions/" + versionId))).andReturn(),
                "$.chunks[?(@.text =~ /Worked on services.*/)].id");
        assertThat(bulletIds).hasSize(1);
        String bulletId = bulletIds.getFirst();

        ResumeVersionSummary child = resumeService.createDerivedVersion(userId, UUID.fromString(versionId),
                Map.of(UUID.fromString(bulletId), "Built event-driven services publishing 100% of order events to Kafka"),
                "Tailored for Acme");

        assertThat(child.versionNumber()).isEqualTo(2);
        assertThat(child.parentVersionId()).isEqualTo(UUID.fromString(versionId));
        String newSource = resumeService.export(userId, child.id()).content();
        assertThat(newSource).isEqualTo(Fixtures.sampleResume().replace(
                "Worked on services that publish order events to Kafka",
                "Built event-driven services publishing 100\\% of order events to Kafka"));
    }

    @Test
    void resumeWithoutBulletsIsRejected() throws Exception {
        mockMvc.perform(as(token, post("/api/v1/resumes")).content(json(Map.of(
                        "name", "Empty", "content", "\\documentclass{article}\\begin{document}Hi\\end{document}"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RESUME_HAS_NO_BULLETS"));
    }

    @Test
    void nonTexUploadIsRejected() throws Exception {
        MockMultipartFile pdf = new MockMultipartFile("file", "resume.pdf", "application/pdf", new byte[] {1, 2, 3});
        mockMvc.perform(multipart("/api/v1/resumes").file(pdf).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_FORMAT"));
    }

    @Test
    void otherUsersCannotReadOrLinkTheVersion() throws Exception {
        String versionId = upload(token);
        String other = newUserToken();

        mockMvc.perform(as(other, get("/api/v1/resume-versions/" + versionId))).andExpect(status().isNotFound());
        mockMvc.perform(as(other, get("/api/v1/resume-versions/" + versionId + "/export")))
                .andExpect(status().isNotFound());

        Map<String, Object> app = new HashMap<>(Map.of("company", "Acme", "role", "SDE", "source", "REFERRAL"));
        app.put("resumeVersionId", versionId);
        mockMvc.perform(as(other, post("/api/v1/applications")).content(json(app))).andExpect(status().isNotFound());
        mockMvc.perform(as(token, post("/api/v1/applications")).content(json(app))).andExpect(status().isCreated());
    }

    @Test
    void listShowsResumesWithVersions() throws Exception {
        upload(token);
        mockMvc.perform(as(token, get("/api/v1/resumes")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("backend-resume"))
                .andExpect(jsonPath("$[0].versions.length()").value(1));
    }

    private String upload(String userToken) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "backend-resume.tex", "application/x-tex",
                Fixtures.sampleResume().getBytes(StandardCharsets.UTF_8));
        MvcResult result = mockMvc.perform(multipart("/api/v1/resumes").file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versions[0].status").value("PROCESSING"))
                .andReturn();
        List<String> ids = read(result, "$.versions[*].id");
        return ids.getFirst();
    }

    private void awaitReady(String versionId) {
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(250)).untilAsserted(() ->
                mockMvc.perform(as(token, get("/api/v1/resume-versions/" + versionId)))
                        .andExpect(jsonPath("$.status").value("READY")));
    }
}
