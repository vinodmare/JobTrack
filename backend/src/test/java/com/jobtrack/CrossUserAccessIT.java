package com.jobtrack;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.jobtrack.jobs.service.JobDiscoveryService;
import com.jobtrack.jobs.source.DiscoveredJobDraft;
import java.time.Instant;
import java.util.Map;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

/**
 * User B must never be able to read or change user A's data, and must not even learn that it exists:
 * every foreign id has to answer 404 (never 403, never 200), and A's data must be unchanged afterwards.
 */
class CrossUserAccessIT extends AbstractIntegrationTest {

    @Autowired JobDiscoveryService jobDiscovery;

    JsonNode userA;
    JsonNode userB;
    long appId;
    long interviewId;
    String appUrl;
    String interviewsUrl;

    @BeforeEach
    void setUp() throws Exception {
        userA = registerRandomUser();
        userB = registerRandomUser();
        appId = createApplication(userA, "Secret Corp", "Secret Role", "OFFER").get("id").asLong();
        interviewId = createInterview(userA, appId, "ONSITE", "2026-03-01T09:00:00Z").get("id").asLong();
        appUrl = "/api/applications/" + appId;
        interviewsUrl = appUrl + "/interviews";
    }

    private Map<String, Object> appBody() {
        return Map.of("company", "Hacked", "roleTitle", "Hacked", "status", "REJECTED");
    }

    private Map<String, Object> interviewBody() {
        return Map.of("type", "HR", "scheduledAt", "2026-04-01T09:00:00Z");
    }

    @Test
    void otherUserCannotReadChangeOrDeleteApplication() throws Exception {
        String b = bearer(userB);
        mockMvc.perform(get(appUrl).header("Authorization", b)).andExpect(status().isNotFound());
        mockMvc.perform(put(appUrl).header("Authorization", b).contentType(MediaType.APPLICATION_JSON)
                .content(json(appBody()))).andExpect(status().isNotFound());
        mockMvc.perform(patch(appUrl + "/status").header("Authorization", b).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("status", "WITHDRAWN")))).andExpect(status().isNotFound());
        mockMvc.perform(delete(appUrl).header("Authorization", b)).andExpect(status().isNotFound());
        mockMvc.perform(get(appUrl + "/history").header("Authorization", b)).andExpect(status().isNotFound());
        mockMvc.perform(post(appUrl + "/restore").header("Authorization", b)).andExpect(status().isNotFound());
    }

    @Test
    void otherUserCannotTouchInterviewsOfAForeignApplication() throws Exception {
        String b = bearer(userB);
        mockMvc.perform(get(interviewsUrl).header("Authorization", b)).andExpect(status().isNotFound());
        mockMvc.perform(post(interviewsUrl).header("Authorization", b).contentType(MediaType.APPLICATION_JSON)
                .content(json(interviewBody()))).andExpect(status().isNotFound());
        mockMvc.perform(get(interviewsUrl + "/" + interviewId).header("Authorization", b)).andExpect(status().isNotFound());
        mockMvc.perform(put(interviewsUrl + "/" + interviewId).header("Authorization", b)
                .contentType(MediaType.APPLICATION_JSON).content(json(interviewBody()))).andExpect(status().isNotFound());
        mockMvc.perform(delete(interviewsUrl + "/" + interviewId).header("Authorization", b)).andExpect(status().isNotFound());
    }

    @Test
    void interviewIdCannotBeReachedThroughTheCallersOwnApplication() throws Exception {
        // B owns an application, but uses A's interview id under B's own application path.
        long bApp = createApplication(userB, "B Corp", "B Role", "APPLIED").get("id").asLong();
        String b = bearer(userB);
        String url = "/api/applications/" + bApp + "/interviews/" + interviewId;
        mockMvc.perform(get(url).header("Authorization", b)).andExpect(status().isNotFound());
        mockMvc.perform(put(url).header("Authorization", b).contentType(MediaType.APPLICATION_JSON)
                .content(json(interviewBody()))).andExpect(status().isNotFound());
        mockMvc.perform(delete(url).header("Authorization", b)).andExpect(status().isNotFound());
    }

    @Test
    void listsAndStatsOnlyContainTheCallersOwnData() throws Exception {
        String b = bearer(userB);
        mockMvc.perform(get("/api/applications").header("Authorization", b))
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/applications").param("q", "Secret").header("Authorization", b))
                .andExpect(jsonPath("$.content", hasSize(0)));
        mockMvc.perform(get("/api/applications/stats").header("Authorization", b))
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.byStatus.OFFER").value(0));
        String exported = mockMvc.perform(get("/api/applications/export.csv").header("Authorization", b))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(exported).doesNotContain("Secret Corp", "Secret Role");
        String archiveList = mockMvc.perform(get("/api/applications/archived").header("Authorization", b))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(archiveList).doesNotContain("Secret Corp");
    }

    @Test
    void ownersDataIsUnchangedAfterTheAttempts() throws Exception {
        String b = bearer(userB);
        mockMvc.perform(put(appUrl).header("Authorization", b).contentType(MediaType.APPLICATION_JSON)
                .content(json(appBody()))).andExpect(status().isNotFound());
        mockMvc.perform(delete(appUrl).header("Authorization", b)).andExpect(status().isNotFound());
        mockMvc.perform(delete(interviewsUrl + "/" + interviewId).header("Authorization", b)).andExpect(status().isNotFound());

        String a = bearer(userA);
        mockMvc.perform(get(appUrl).header("Authorization", a))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.company").value("Secret Corp"))
                .andExpect(jsonPath("$.status").value("OFFER"));
        mockMvc.perform(get(interviewsUrl).header("Authorization", a))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void foreignIdIsIndistinguishableFromAMissingId() throws Exception {
        String b = bearer(userB);
        String foreign = mockMvc.perform(get(appUrl).header("Authorization", b))
                .andReturn().getResponse().getContentAsString();
        String missing = mockMvc.perform(get("/api/applications/999999999").header("Authorization", b))
                .andReturn().getResponse().getContentAsString();
        JsonNode f = objectMapper.readTree(foreign);
        JsonNode m = objectMapper.readTree(missing);
        org.assertj.core.api.Assertions.assertThat(f.get("status")).isEqualTo(m.get("status"));
        org.assertj.core.api.Assertions.assertThat(f.get("message")).isEqualTo(m.get("message"));
    }

    @Test
    void otherUserCannotReadChangeOrDeleteAResume() throws Exception {
        String a = bearer(userA);
        String b = bearer(userB);
        String body = mockMvc.perform(multipart("/api/resumes")
                        .file(new MockMultipartFile("file", "private-resume.pdf", MediaType.APPLICATION_PDF_VALUE, ResumePdfFixtures.validPdf()))
                        .header("Authorization", a))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long resumeId = objectMapper.readTree(body).get("id").asLong();

        mockMvc.perform(get("/api/resumes").header("Authorization", b))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/resumes/" + resumeId).header("Authorization", b)).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/resumes/" + resumeId + "/primary").header("Authorization", b)).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/resumes/" + resumeId).header("Authorization", b)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/resumes/" + resumeId).header("Authorization", a))
                .andExpect(status().isOk()).andExpect(jsonPath("$.originalFilename").value("private-resume.pdf"));
        mockMvc.perform(post("/api/resumes/" + resumeId + "/analysis").header("Authorization", a)
                        .contentType(MediaType.APPLICATION_JSON).content(json(java.util.Map.of("targetRole", "Backend Engineer"))))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/resumes/" + resumeId + "/analysis").header("Authorization", b))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/resumes/" + resumeId + "/analysis").header("Authorization", b)
                        .contentType(MediaType.APPLICATION_JSON).content(json(java.util.Map.of("targetRole", "Backend Engineer"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/resumes/" + resumeId + "/analysis").header("Authorization", a))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void savedSearchIdsArePrivateAndForeignIdsReturnNotFound() throws Exception {
        String a = bearer(userA);
        String b = bearer(userB);
        Map<String, Object> search = Map.of("name", "Backend roles", "keywords", "Java", "location", "London",
                "remote", true, "minSalary", 50000, "frequency", "WEEKLY");
        String response = mockMvc.perform(post("/api/saved-searches").header("Authorization", a)
                        .contentType(MediaType.APPLICATION_JSON).content(json(search)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(response).get("id").asLong();
        mockMvc.perform(get("/api/saved-searches").header("Authorization", b))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(put("/api/saved-searches/" + id).header("Authorization", b)
                        .contentType(MediaType.APPLICATION_JSON).content(json(search)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/saved-searches/" + id).header("Authorization", b))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/saved-searches").header("Authorization", a))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("Backend roles"));
    }

    @Test
    void discoveredListingsAreGlobalButDismissalAndTrackingArePerUser() throws Exception {
        String company = "Public Job " + java.util.UUID.randomUUID();
        jobDiscovery.ingest("ARBEITNOW", List.of(new DiscoveredJobDraft("it-" + java.util.UUID.randomUUID(),
                "Java Engineer", company, "Remote", true, 100000, 140000,
                "Build Java services", "https://jobs.example.test/role", Instant.now())));
        String a = bearer(userA);
        String b = bearer(userB);
        String body = mockMvc.perform(get("/api/jobs").param("q", company).header("Authorization", a))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(1)))
                .andReturn().getResponse().getContentAsString();
        long jobId = objectMapper.readTree(body).path("content").get(0).path("id").asLong();

        String tracked = mockMvc.perform(post("/api/jobs/" + jobId + "/track").header("Authorization", a))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.source").value("DISCOVERED"))
                .andExpect(jsonPath("$.status").value("WISHLIST"))
                .andReturn().getResponse().getContentAsString();
        long trackedApplicationId = objectMapper.readTree(tracked).path("id").asLong();
        mockMvc.perform(get("/api/jobs").param("q", company).header("Authorization", a))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(0)));
        mockMvc.perform(get("/api/jobs").param("q", company).header("Authorization", b))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(1)));
        mockMvc.perform(post("/api/jobs/" + jobId + "/dismiss").header("Authorization", b))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/jobs").param("q", company).header("Authorization", b))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(0)));
        mockMvc.perform(get("/api/applications/" + trackedApplicationId).header("Authorization", b))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/applications/" + trackedApplicationId).header("Authorization", a))
                .andExpect(status().isOk()).andExpect(jsonPath("$.company").value(company));
    }

    @Test
    void matchingPreferencesAndScoresArePrivateToEachUser() throws Exception {
        String company = "Private Match " + java.util.UUID.randomUUID();
        jobDiscovery.ingest("ARBEITNOW", List.of(new DiscoveredJobDraft("match-" + java.util.UUID.randomUUID(),
                "Java Backend Engineer", company, "Bengaluru", false, 100000, 140000,
                "Java Spring Boot SQL", "https://jobs.example.test/match", Instant.now())));
        String a = bearer(userA);
        String b = bearer(userB);
        mockMvc.perform(multipart("/api/resumes")
                        .file(new MockMultipartFile("file", "match-resume.pdf", MediaType.APPLICATION_PDF_VALUE, ResumePdfFixtures.validPdf()))
                        .header("Authorization", a))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/matches/preferences").header("Authorization", b)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("preferredLocation", "Chennai", "remotePreference", "REMOTE_ONLY", "minSalary", 200000,
                                "preferredRoles", List.of("Java Developer"), "preferredSkills", List.of("Spring Boot", "SQL"),
                                "experienceLevel", "ENTRY_LEVEL", "minimumMatchScore", 82, "recommendationFrequency", "WEEKLY"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.preferredLocation").value("Chennai"))
                .andExpect(jsonPath("$.preferredRoles[0]").value("Java Developer"))
                .andExpect(jsonPath("$.minimumMatchScore").value(82))
                .andExpect(jsonPath("$.recommendationFrequency").value("WEEKLY"));
        mockMvc.perform(get("/api/matches/preferences").header("Authorization", a))
                .andExpect(status().isOk()).andExpect(jsonPath("$.preferredLocation").doesNotExist())
                .andExpect(jsonPath("$.remotePreference").value("ANY"))
                .andExpect(jsonPath("$.preferredRoles", hasSize(0)))
                .andExpect(jsonPath("$.recommendationFrequency").value("NEVER"));
        mockMvc.perform(get("/api/matches").header("Authorization", a))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].job.company", hasItem(company)));
        mockMvc.perform(get("/api/matches").header("Authorization", b))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/matches/preferences").header("Authorization", b))
                .andExpect(status().isOk()).andExpect(jsonPath("$.preferredLocation").value("Chennai"))
                .andExpect(jsonPath("$.preferredSkills", hasSize(2)))
                .andExpect(jsonPath("$.experienceLevel").value("ENTRY_LEVEL"));
    }

    @Test
    void notificationPreferencesAndEmailSuggestionsArePrivateAndRequireConfirmation() throws Exception {
        JsonNode mailApplication = createApplication(userA, "MailCo", "Software Engineer", "APPLIED");
        long applicationId = mailApplication.path("id").asLong();
        String a = bearer(userA);
        String b = bearer(userB);
        String suggestionJson = mockMvc.perform(post("/api/email/suggestions/scan").header("Authorization", a)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("subject", "Interview invitation from MailCo", "sender", "recruiting@mailco.example",
                                "body", "MailCo would like to schedule an interview."))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.suggestedStatus").value("INTERVIEW"))
                .andReturn().getResponse().getContentAsString();
        long suggestionId = objectMapper.readTree(suggestionJson).path("id").asLong();
        mockMvc.perform(get("/api/email/suggestions").header("Authorization", b))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(post("/api/email/suggestions/" + suggestionId + "/accept").header("Authorization", b))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/applications/" + applicationId).header("Authorization", a))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPLIED"));
        mockMvc.perform(put("/api/notifications/preferences").header("Authorization", b)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("digestEnabled", true, "followUpReminders", true, "interviewReminders", false,
                                "weeklySummary", true, "strongMatches", false))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.digestEnabled").value(true));
        mockMvc.perform(get("/api/notifications/preferences").header("Authorization", a))
                .andExpect(status().isOk()).andExpect(jsonPath("$.digestEnabled").value(false));
        mockMvc.perform(post("/api/email/suggestions/" + suggestionId + "/accept").header("Authorization", a))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/applications/" + applicationId).header("Authorization", a))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("INTERVIEW"));
        mockMvc.perform(get("/api/email/suggestions").header("Authorization", a))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void interviewPreparationAndMockSessionsArePrivateToTheirOwner() throws Exception {
        long applicationId = createApplication(userA, "Interview Co", "Java Engineer", "APPLIED").path("id").asLong();
        String a = bearer(userA);
        String b = bearer(userB);
        mockMvc.perform(multipart("/api/resumes")
                        .file(new MockMultipartFile("file", "interview-resume.pdf", MediaType.APPLICATION_PDF_VALUE, ResumePdfFixtures.validPdf()))
                        .header("Authorization", a))
                .andExpect(status().isCreated());
        String preparationJson = mockMvc.perform(post("/api/applications/" + applicationId + "/interview-prep").header("Authorization", a))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.report.questions", hasSize(5)))
                .andReturn().getResponse().getContentAsString();
        long preparationId = objectMapper.readTree(preparationJson).path("id").asLong();
        mockMvc.perform(get("/api/applications/" + applicationId + "/interview-prep").header("Authorization", b))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/applications/" + applicationId + "/interview-prep").header("Authorization", b))
                .andExpect(status().isNotFound());
        String sessionJson = mockMvc.perform(post("/api/interview-prep/" + preparationId + "/sessions").header("Authorization", a))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn().getResponse().getContentAsString();
        long sessionId = objectMapper.readTree(sessionJson).path("id").asLong();
        mockMvc.perform(get("/api/interview-prep/sessions/" + sessionId).header("Authorization", b))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/interview-prep/sessions/" + sessionId + "/answers").header("Authorization", b)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("questionIndex", 0, "answer", "I would validate the request and check ownership."))))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/interview-prep/sessions/" + sessionId + "/answers").header("Authorization", a)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("questionIndex", 0, "answer", "I would validate the request and check ownership."))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.answers", hasSize(1)))
                .andExpect(jsonPath("$.answers[0].score").value(70));
    }

    @Test
    void analyticsAggregatesOnlyTheSignedInUsersApplications() throws Exception {
        mockMvc.perform(get("/api/analytics").header("Authorization", bearer(userA)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.funnel.applied").value(1))
                .andExpect(jsonPath("$.funnel.offers").value(1))
                .andExpect(jsonPath("$.sourceEffectiveness[0].source").value("MANUAL"));
        mockMvc.perform(get("/api/analytics").header("Authorization", bearer(userB)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.funnel.applied").value(0))
                .andExpect(jsonPath("$.funnel.offers").value(0));
    }
}
