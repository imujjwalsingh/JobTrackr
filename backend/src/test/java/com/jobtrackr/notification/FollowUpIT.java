package com.jobtrackr.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jobtrackr.notification.service.FollowUpReminderJob;
import com.jobtrackr.support.AbstractIntegrationTest;
import com.jobtrackr.support.RecordingEmailSender;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class FollowUpIT extends AbstractIntegrationTest {

    @Autowired
    private FollowUpReminderJob job;

    @Autowired
    private RecordingEmailSender emails;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void staleAppliedApplicationsGetExactlyOneReminder() throws Exception {
        TestUser user = newUser();
        String stale = createApplied(user.token(), "Stale Corp");
        createApplied(user.token(), "Fresh Corp");
        backdate(stale, 9);

        mockMvc.perform(as(user.token(), get("/api/v1/follow-ups")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].company").value("Stale Corp"))
                .andExpect(jsonPath("$[0].daysWaiting").value(9))
                .andExpect(jsonPath("$[0].reminderSent").value(false));

        job.run();
        job.run(); // idempotent: same wait, no second email

        assertThat(emails.sentTo(user.email())).singleElement().satisfies(email -> {
            assertThat(email.subject()).isEqualTo("Follow up with Stale Corp?");
            assertThat(email.body()).contains("9 days ago");
        });
        mockMvc.perform(as(user.token(), get("/api/v1/follow-ups")))
                .andExpect(jsonPath("$[0].reminderSent").value(true));
    }

    @Test
    void movingOnFromAppliedClearsTheFollowUp() throws Exception {
        TestUser user = newUser();
        String id = createApplied(user.token(), "Moving Corp");
        backdate(id, 10);

        mockMvc.perform(as(user.token(), post("/api/v1/applications/" + id + "/stage"))
                        .content(json(Map.of("stage", "INTERVIEWING"))))
                .andExpect(status().isOk());

        mockMvc.perform(as(user.token(), get("/api/v1/follow-ups")))
                .andExpect(jsonPath("$.length()").value(0));
    }

    private String createApplied(String token, String company) throws Exception {
        return read(mockMvc.perform(as(token, post("/api/v1/applications")).content(json(Map.of(
                        "company", company, "role", "Backend Engineer", "source", "CAREERS_PAGE", "stage", "APPLIED"))))
                .andExpect(status().isCreated()).andReturn(), "$.id");
    }

    private void backdate(String applicationId, int days) {
        jdbc.update("UPDATE job_applications SET stage_changed_at = now() - make_interval(days => ?) WHERE id = ?",
                days, UUID.fromString(applicationId));
    }
}
