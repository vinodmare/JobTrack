package com.jobtrack;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class InterviewIT extends AbstractIntegrationTest {

    @Test
    void dashboardShowsOnlyTheCallersUpcomingUnresolvedInterviews() throws Exception {
        JsonNode owner = registerRandomUser();
        JsonNode anotherUser = registerRandomUser();
        long ownerApplication = createApplication(owner, "Upcoming Co", "Engineer", "INTERVIEW").get("id").asLong();
        long otherApplication = createApplication(anotherUser, "Private Co", "Designer", "INTERVIEW").get("id").asLong();
        Instant soon = Instant.now().plusSeconds(86_400);
        createInterview(owner, ownerApplication, "PHONE", soon.toString());
        createInterview(owner, ownerApplication, "HR", Instant.now().minusSeconds(3_600).toString());
        mockMvc.perform(post("/api/applications/" + ownerApplication + "/interviews")
                        .header("Authorization", bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "TECHNICAL", "scheduledAt", soon.plusSeconds(3_600).toString(), "outcome", "Completed"))))
                .andExpect(status().isCreated());
        createInterview(anotherUser, otherApplication, "ONSITE", soon.plusSeconds(7_200).toString());

        mockMvc.perform(get("/api/dashboard/upcoming-interviews").header("Authorization", bearer(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].company").value("Upcoming Co"))
                .andExpect(jsonPath("$[0].roleTitle").value("Engineer"))
                .andExpect(jsonPath("$[0].type").value("PHONE"));
        mockMvc.perform(get("/api/dashboard/upcoming-interviews").header("Authorization", bearer(anotherUser)))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].company").value("Private Co"));
    }

    @Test
    void createListUpdateDeleteLifecycleOrderedByScheduledTime() throws Exception {
        JsonNode auth = registerRandomUser();
        long appId = createApplication(auth, "Acme", "Dev", "INTERVIEW").get("id").asLong();
        String base = "/api/applications/" + appId + "/interviews";

        JsonNode later = createInterview(auth, appId, "TECHNICAL", "2026-03-02T10:00:00Z");
        createInterview(auth, appId, "PHONE", "2026-03-01T09:00:00Z");

        mockMvc.perform(get(base).header("Authorization", bearer(auth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].type", contains("PHONE", "TECHNICAL")));

        mockMvc.perform(put(base + "/" + later.get("id").asLong()).header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "ONSITE", "scheduledAt", "2026-03-05T10:00:00Z",
                                "outcome", "Passed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("ONSITE"))
                .andExpect(jsonPath("$.outcome").value("Passed"))
                .andExpect(jsonPath("$.applicationId").value(appId));

        mockMvc.perform(delete(base + "/" + later.get("id").asLong()).header("Authorization", bearer(auth)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(base + "/" + later.get("id").asLong()).header("Authorization", bearer(auth)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(base).header("Authorization", bearer(auth)))
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void validationRequiresTypeAndScheduledAt() throws Exception {
        JsonNode auth = registerRandomUser();
        long appId = createApplication(auth, "Acme", "Dev", "INTERVIEW").get("id").asLong();
        mockMvc.perform(post("/api/applications/" + appId + "/interviews").header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("type")))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("scheduledAt")));
    }

    @Test
    void deletingTheApplicationRemovesItsInterviews() throws Exception {
        JsonNode auth = registerRandomUser();
        long appId = createApplication(auth, "Acme", "Dev", "INTERVIEW").get("id").asLong();
        long interviewId = createInterview(auth, appId, "HR", "2026-03-01T09:00:00Z").get("id").asLong();
        mockMvc.perform(delete("/api/applications/" + appId).header("Authorization", bearer(auth)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/applications/" + appId + "/interviews/" + interviewId)
                        .header("Authorization", bearer(auth)))
                .andExpect(status().isNotFound());
    }
}
