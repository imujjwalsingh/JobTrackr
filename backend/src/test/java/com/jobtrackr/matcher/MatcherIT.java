package com.jobtrackr.matcher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jobtrackr.support.AbstractIntegrationTest;
import com.jobtrackr.support.Fixtures;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

/** The core feature end to end: JD + resume -> pgvector match -> guarded rewrites -> tailored version. */
class MatcherIT extends AbstractIntegrationTest {

    private String token;
    private String jdId;
    private String versionId;

    @BeforeEach
    void setUp() throws Exception {
        token = newUserToken();
        jdId = importJd(Fixtures.MATCH_JD_TEXT);
        versionId = uploadResume();
        awaitJson("/api/v1/job-descriptions/" + jdId, "READY");
        awaitJson("/api/v1/resume-versions/" + versionId, "READY");
    }

    @Test
    void producesScoresGapsAndGuardedSuggestions() throws Exception {
        String reportId = requestMatch(null);
        awaitJson("/api/v1/match-reports/" + reportId, "DONE");

        MvcResult report = mockMvc.perform(as(token, get("/api/v1/match-reports/" + reportId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.missingSkills", hasItem("Kubernetes")))
                .andExpect(jsonPath("$.undersoldSkills", hasItem("AWS")))
                .andExpect(jsonPath("$.requirements[?(@.text == 'Kafka')].status", hasItem("MATCHED")))
                .andExpect(jsonPath("$.requirements[?(@.text == 'Kafka')].keywordMatch", hasItem(true)))
                .andReturn();

        int overall = read(report, "$.overallScore");
        int keywords = read(report, "$.breakdown.keywords");
        assertThat(overall).isBetween(1, 99);
        assertThat(keywords).isLessThan(100); // Kubernetes is nowhere in the resume

        List<String> statuses = read(report, "$.suggestions[*].status");
        List<String> guardReasons = read(report, "$.suggestions[?(@.status == 'BLOCKED')].guardReason");
        assertThat(statuses).contains("PENDING", "BLOCKED");
        assertThat(guardReasons).anySatisfy(r -> assertThat(r).contains("Kubernetes"));
        assertThat(guardReasons).anySatisfy(r -> assertThat(r).contains("35%"));
    }

    @Test
    void acceptedSuggestionsBecomeATailoredVersionLinkedToTheApplication() throws Exception {
        String applicationId = createApplication();
        String reportId = requestMatch(applicationId);
        awaitJson("/api/v1/match-reports/" + reportId, "DONE");
        MvcResult report = mockMvc.perform(as(token, get("/api/v1/match-reports/" + reportId))).andReturn();

        // Nothing accepted yet
        mockMvc.perform(as(token, post("/api/v1/match-reports/" + reportId + "/tailored-version")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NO_ACCEPTED_SUGGESTIONS"));

        // Blocked suggestions can't be accepted
        List<String> blocked = read(report, "$.suggestions[?(@.status == 'BLOCKED')].id");
        mockMvc.perform(as(token, patch("/api/v1/match-reports/" + reportId + "/suggestions/" + blocked.getFirst()))
                        .content(json(Map.of("decision", "ACCEPTED"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SUGGESTION_BLOCKED"));

        List<String> pending = read(report, "$.suggestions[?(@.status == 'PENDING')].id");
        List<String> suggested = read(report, "$.suggestions[?(@.status == 'PENDING')].suggestedText");
        mockMvc.perform(as(token, patch("/api/v1/match-reports/" + reportId + "/suggestions/" + pending.getFirst()))
                        .content(json(Map.of("decision", "ACCEPTED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        MvcResult tailored = mockMvc.perform(as(token, post("/api/v1/match-reports/" + reportId + "/tailored-version")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNumber").value(2))
                .andExpect(jsonPath("$.label").value("Tailored: Backend Engineer, Payments"))
                .andReturn();
        String tailoredId = read(tailored, "$.id");

        String exported = mockMvc.perform(as(token, get("/api/v1/resume-versions/" + tailoredId + "/export")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(exported).contains(suggested.getFirst().replace("%", "\\%"));

        mockMvc.perform(as(token, get("/api/v1/applications/" + applicationId)))
                .andExpect(jsonPath("$.resumeVersionId").value(tailoredId));
        mockMvc.perform(as(token, patch("/api/v1/match-reports/" + reportId + "/suggestions/" + pending.getFirst()))
                        .content(json(Map.of("decision", "REJECTED"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REPORT_FINALIZED"));
    }

    @Test
    void matchingRequiresAReadyJobDescription() throws Exception {
        String failedJd = read(mockMvc.perform(as(token, post("/api/v1/job-descriptions"))
                .content(json(Map.of("url", "https://careers.example.invalid/1")))).andReturn(), "$.id");
        awaitJson("/api/v1/job-descriptions/" + failedJd, "FAILED");

        mockMvc.perform(as(token, post("/api/v1/match-reports"))
                        .content(json(Map.of("jobDescriptionId", failedJd, "resumeVersionId", versionId))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("JD_NOT_READY"));
    }

    @Test
    void reportsArePrivate() throws Exception {
        String reportId = requestMatch(null);
        String other = newUserToken();

        mockMvc.perform(as(other, get("/api/v1/match-reports/" + reportId))).andExpect(status().isNotFound());
        mockMvc.perform(as(other, post("/api/v1/match-reports"))
                        .content(json(Map.of("jobDescriptionId", jdId, "resumeVersionId", versionId))))
                .andExpect(status().isNotFound());
    }

    private String requestMatch(String applicationId) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("jobDescriptionId", jdId, "resumeVersionId", versionId));
        if (applicationId != null) {
            body.put("applicationId", applicationId);
        }
        return read(mockMvc.perform(as(token, post("/api/v1/match-reports")).content(json(body)))
                .andExpect(status().isAccepted())
                .andReturn(), "$.id");
    }

    private String importJd(String text) throws Exception {
        return read(mockMvc.perform(as(token, post("/api/v1/job-descriptions")).content(json(Map.of("text", text))))
                .andExpect(status().isAccepted()).andReturn(), "$.id");
    }

    private String uploadResume() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "resume.tex", "application/x-tex",
                Fixtures.sampleResume().getBytes(StandardCharsets.UTF_8));
        MvcResult result = mockMvc.perform(multipart("/api/v1/resumes").file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isCreated()).andReturn();
        List<String> ids = read(result, "$.versions[*].id");
        return ids.getFirst();
    }

    private String createApplication() throws Exception {
        return read(mockMvc.perform(as(token, post("/api/v1/applications")).content(json(Map.of(
                "company", "Acme Pay", "role", "Backend Engineer", "source", "LINKEDIN", "jobDescriptionId", jdId))))
                .andExpect(status().isCreated()).andReturn(), "$.id");
    }

    private void awaitJson(String path, String expectedStatus) {
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(250)).untilAsserted(() ->
                mockMvc.perform(as(token, get(path))).andExpect(jsonPath("$.status").value(expectedStatus)));
    }
}
