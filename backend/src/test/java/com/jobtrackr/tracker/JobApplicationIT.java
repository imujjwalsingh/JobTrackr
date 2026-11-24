package com.jobtrackr.tracker;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jobtrackr.support.AbstractIntegrationTest;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

class JobApplicationIT extends AbstractIntegrationTest {

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        token = newUserToken();
    }

    @Test
    void createReadAndListApplications() throws Exception {
        MvcResult created = mockMvc.perform(as(token, post("/api/v1/applications"))
                        .content(json(body("Acme", "Backend Engineer"))))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.stage").value("WISHLIST"))
                .andExpect(jsonPath("$.allowedNextStages[0]").value("APPLIED"))
                .andExpect(jsonPath("$.version").value(0))
                .andReturn();
        String id = read(created, "$.id");

        mockMvc.perform(as(token, get("/api/v1/applications/" + id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.company").value("Acme"));

        mockMvc.perform(as(token, post("/api/v1/applications")).content(json(body("Globex", "SDE 2"))))
                .andExpect(status().isCreated());

        mockMvc.perform(as(token, get("/api/v1/applications").param("q", "glob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].company").value("Globex"));
    }

    @Test
    void stageTransitionsAreValidatedAndRecorded() throws Exception {
        String id = create("Initech", "Java Developer");

        mockMvc.perform(as(token, post("/api/v1/applications/" + id + "/stage"))
                        .content(json(Map.of("stage", "APPLIED", "note", "Referral by a friend"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stage").value("APPLIED"))
                .andExpect(jsonPath("$.appliedOn").isNotEmpty());

        mockMvc.perform(as(token, post("/api/v1/applications/" + id + "/stage"))
                        .content(json(Map.of("stage", "WISHLIST"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STAGE_TRANSITION"));

        mockMvc.perform(as(token, post("/api/v1/applications/" + id + "/stage"))
                        .content(json(Map.of("stage", "INTERVIEWING"))))
                .andExpect(status().isOk());

        mockMvc.perform(as(token, get("/api/v1/applications/" + id + "/history")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].toStage").value("WISHLIST"))
                .andExpect(jsonPath("$[1].fromStage").value("WISHLIST"))
                .andExpect(jsonPath("$[1].toStage").value("APPLIED"))
                .andExpect(jsonPath("$[1].note").value("Referral by a friend"))
                .andExpect(jsonPath("$[2].toStage").value("INTERVIEWING"));
    }

    @Test
    void updateRequiresTheCurrentVersion() throws Exception {
        String id = create("Hooli", "Platform Engineer");
        Map<String, Object> update = body("Hooli", "Senior Platform Engineer");
        update.put("version", 0);

        mockMvc.perform(as(token, put("/api/v1/applications/" + id)).content(json(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("Senior Platform Engineer"))
                .andExpect(jsonPath("$.version").value(1));

        // Same stale version again -> someone else's change would be lost -> 409
        mockMvc.perform(as(token, put("/api/v1/applications/" + id)).content(json(update)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    void otherUsersApplicationsAreInvisible() throws Exception {
        String id = create("Umbrella", "SDE");
        String intruder = newUserToken();

        mockMvc.perform(as(intruder, get("/api/v1/applications/" + id)))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(intruder, delete("/api/v1/applications/" + id)))
                .andExpect(status().isNotFound());
        mockMvc.perform(as(intruder, post("/api/v1/applications/" + id + "/stage"))
                        .content(json(Map.of("stage", "APPLIED"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void validationErrorsAreReported() throws Exception {
        Map<String, Object> invalid = body("", "Role");
        invalid.put("salaryCurrency", "rupees");
        invalid.put("jobUrl", "not a url");

        mockMvc.perform(as(token, post("/api/v1/applications")).content(json(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(3));

        Map<String, Object> badRange = body("Acme", "Role");
        badRange.put("salaryMin", 30);
        badRange.put("salaryMax", 10);
        mockMvc.perform(as(token, post("/api/v1/applications")).content(json(badRange)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SALARY_RANGE"));
    }

    @Test
    void boardGroupsApplicationsByStageInPipelineOrder() throws Exception {
        create("A Corp", "Dev");
        String applied = create("B Corp", "Dev");
        mockMvc.perform(as(token, post("/api/v1/applications/" + applied + "/stage"))
                .content(json(Map.of("stage", "APPLIED"))));

        mockMvc.perform(as(token, get("/api/v1/applications/board")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7))
                .andExpect(jsonPath("$[0].stage").value("WISHLIST"))
                .andExpect(jsonPath("$[0].applications.length()").value(1))
                .andExpect(jsonPath("$[1].stage").value("APPLIED"))
                .andExpect(jsonPath("$[1].applications[0].company").value("B Corp"));
    }

    @Test
    void deleteRemovesTheApplication() throws Exception {
        String id = create("Soylent", "Dev");

        mockMvc.perform(as(token, delete("/api/v1/applications/" + id))).andExpect(status().isNoContent());
        mockMvc.perform(as(token, get("/api/v1/applications/" + id))).andExpect(status().isNotFound());
    }

    @Test
    void unknownSortPropertyIsABadRequest() throws Exception {
        mockMvc.perform(as(token, get("/api/v1/applications").param("sort", "nonsense")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SORT"));
    }

    private String create(String company, String role) throws Exception {
        MvcResult result = mockMvc.perform(as(token, post("/api/v1/applications")).content(json(body(company, role))))
                .andExpect(status().isCreated())
                .andReturn();
        return read(result, "$.id");
    }

    private static Map<String, Object> body(String company, String role) {
        Map<String, Object> body = new HashMap<>();
        body.put("company", company);
        body.put("role", role);
        body.put("source", "LINKEDIN");
        return body;
    }
}
