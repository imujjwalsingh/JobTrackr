package com.jobtrackr.jd;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static com.jobtrackr.support.Fixtures.JD_TEXT;
import com.jobtrackr.support.AbstractIntegrationTest;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

/** Full async path: REST -> outbox -> relay -> Kafka -> worker -> Postgres/pgvector -> REST. */
class JobDescriptionIT extends AbstractIntegrationTest {

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        token = newUserToken();
    }

    @Test
    void pastedJobDescriptionIsAnalysedAsynchronously() throws Exception {
        MvcResult accepted = mockMvc.perform(as(token, post("/api/v1/job-descriptions"))
                        .content(json(Map.of("text", JD_TEXT))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        String id = read(accepted, "$.id");

        awaitStatus(id, "READY");

        mockMvc.perform(as(token, get("/api/v1/job-descriptions/" + id)))
                .andExpect(jsonPath("$.roleTitle").value("Senior Backend Engineer"))
                .andExpect(jsonPath("$.minYearsExperience").value(3))
                .andExpect(jsonPath("$.extractedBy").value(com.jobtrackr.support.ScriptedLlmConfiguration.NAME))
                .andExpect(jsonPath("$.requirements[?(@.category == 'SKILL' && @.priority == 'REQUIRED')].skill",
                        hasItems("Java", "Spring Boot", "Kafka")))
                .andExpect(jsonPath("$.requirements[?(@.category == 'SKILL' && @.priority == 'NICE_TO_HAVE')].skill",
                        hasItems("Kubernetes", "AWS")))
                .andExpect(jsonPath("$.requirements[?(@.category == 'RESPONSIBILITY')]").isNotEmpty());
    }

    @Test
    void unreachableUrlEndsAsFailedAndCanBeRetried() throws Exception {
        MvcResult accepted = mockMvc.perform(as(token, post("/api/v1/job-descriptions"))
                        .content(json(Map.of("url", "https://jobs.example.invalid/backend-engineer"))))
                .andExpect(status().isAccepted())
                .andReturn();
        String id = read(accepted, "$.id");

        awaitStatus(id, "FAILED");
        mockMvc.perform(as(token, get("/api/v1/job-descriptions/" + id)))
                .andExpect(jsonPath("$.failureReason").value(org.hamcrest.Matchers.containsString("resolve")));

        mockMvc.perform(as(token, post("/api/v1/job-descriptions/" + id + "/retry")))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void internalUrlsAreRejectedImmediately() throws Exception {
        mockMvc.perform(as(token, post("/api/v1/job-descriptions"))
                        .content(json(Map.of("url", "http://localhost:8080/actuator/env"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_JD_URL"));
    }

    @Test
    void emptyImportIsRejected() throws Exception {
        mockMvc.perform(as(token, post("/api/v1/job-descriptions")).content(json(Map.of("text", "   "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("JD_SOURCE_REQUIRED"));
    }

    @Test
    void applicationCanOnlyLinkTheUsersOwnJobDescription() throws Exception {
        String jdId = read(mockMvc.perform(as(token, post("/api/v1/job-descriptions"))
                .content(json(Map.of("text", JD_TEXT)))).andReturn(), "$.id");

        Map<String, Object> app = new HashMap<>(Map.of("company", "Acme", "role", "SDE", "source", "LINKEDIN"));
        app.put("jobDescriptionId", jdId);
        mockMvc.perform(as(token, post("/api/v1/applications")).content(json(app)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.jobDescriptionId").value(jdId));

        String other = newUserToken();
        mockMvc.perform(as(other, post("/api/v1/applications")).content(json(app)))
                .andExpect(status().isNotFound());
    }

    private void awaitStatus(String id, String expected) {
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(250)).untilAsserted(() ->
                mockMvc.perform(as(token, get("/api/v1/job-descriptions/" + id)))
                        .andExpect(jsonPath("$.status").value(expected)));
    }
}
