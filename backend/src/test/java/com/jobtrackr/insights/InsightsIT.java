package com.jobtrackr.insights;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jobtrackr.support.AbstractIntegrationTest;
import com.jobtrackr.support.Fixtures;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class InsightsIT extends AbstractIntegrationTest {

    @Test
    void aggregatesTheUsersPipeline() throws Exception {
        String token = newUserToken();
        String resumeVersion = createResume(token);

        String offer = create(token, "LINKEDIN", "WISHLIST", null);
        move(token, offer, "APPLIED");
        move(token, offer, "INTERVIEWING");
        move(token, offer, "OFFER");
        create(token, "LINKEDIN", "APPLIED", resumeVersion);
        String rejected = create(token, "REFERRAL", "APPLIED", null);
        move(token, rejected, "REJECTED");
        create(token, "NAUKRI", "WISHLIST", null);

        String jd = read(mockMvc.perform(as(token, post("/api/v1/job-descriptions"))
                .content(json(Map.of("text", Fixtures.JD_TEXT)))).andReturn(), "$.id");
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                mockMvc.perform(as(token, get("/api/v1/job-descriptions/" + jd))).andExpect(jsonPath("$.status").value("READY")));

        mockMvc.perform(as(token, get("/api/v1/insights")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalApplications").value(4))
                .andExpect(jsonPath("$.summary.applied").value(3))
                .andExpect(jsonPath("$.summary.responses").value(2))
                .andExpect(jsonPath("$.summary.callbacks").value(1))
                .andExpect(jsonPath("$.summary.offers").value(1))
                .andExpect(jsonPath("$.summary.responseRate").value(66.7))
                .andExpect(jsonPath("$.summary.byStage.OFFER").value(1))
                .andExpect(jsonPath("$.bySource[?(@.source == 'LINKEDIN')].callbackRate", hasItem(50.0)))
                .andExpect(jsonPath("$.bySource[?(@.source == 'REFERRAL')].responseRate", hasItem(100.0)))
                .andExpect(jsonPath("$.byResumeVersion[0].applied").value(1))
                .andExpect(jsonPath("$.byResumeVersion[0].label").value("Original"))
                .andExpect(jsonPath("$.topSkills[*].skill", hasItem("Java")))
                .andExpect(jsonPath("$.funnel[*].step").value(org.hamcrest.Matchers.contains(
                        "Tracked", "Applied", "Callback", "Interview", "Offer")))
                .andExpect(jsonPath("$.funnel[*].count").value(org.hamcrest.Matchers.contains(4, 3, 1, 1, 1)));
    }

    @Test
    void emptyAccountHasZeroesNotErrors() throws Exception {
        String token = newUserToken();
        mockMvc.perform(as(token, get("/api/v1/insights")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalApplications").value(0))
                .andExpect(jsonPath("$.summary.responseRate").value(0.0))
                .andExpect(jsonPath("$.funnel[0].count").value(0));
    }

    private String create(String token, String source, String stage, String resumeVersionId) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("company", "Co " + source, "role", "SDE", "source", source,
                "stage", stage));
        if (resumeVersionId != null) {
            body.put("resumeVersionId", resumeVersionId);
        }
        return read(mockMvc.perform(as(token, post("/api/v1/applications")).content(json(body)))
                .andExpect(status().isCreated()).andReturn(), "$.id");
    }

    private void move(String token, String id, String stage) throws Exception {
        mockMvc.perform(as(token, post("/api/v1/applications/" + id + "/stage")).content(json(Map.of("stage", stage))))
                .andExpect(status().isOk());
    }

    private String createResume(String token) throws Exception {
        List<String> ids = read(mockMvc.perform(as(token, post("/api/v1/resumes"))
                        .content(json(Map.of("name", "Backend", "content", Fixtures.sampleResume()))))
                .andExpect(status().isCreated()).andReturn(), "$.versions[*].id");
        return ids.getFirst();
    }
}
