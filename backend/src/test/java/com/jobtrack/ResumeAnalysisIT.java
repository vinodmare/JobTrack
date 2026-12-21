package com.jobtrack;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

class ResumeAnalysisIT extends AbstractIntegrationTest {
    @Test
    void ownerCanCreateAndReadCachedAnalysisHistoryAndDeletingResumeCascades() throws Exception {
        JsonNode alice = registerRandomUser();
        String token = bearer(alice);
        long resumeId = upload(token);
        String request = json(Map.of("targetRole", "Backend Engineer", "jobDescription", "Build services with Java and Docker."));

        String first = mockMvc.perform(post("/api/resumes/" + resumeId + "/analysis")
                        .header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.overallScore").value(greaterThan(0)))
                .andExpect(jsonPath("$.summary").value(org.hamcrest.Matchers.containsString("Local text review recognized")))
                .andExpect(jsonPath("$.skillsDetected", hasItems("Java", "Spring Boot", "SQL", "Docker")))
                .andExpect(jsonPath("$.targetRole").value("Backend Engineer"))
                .andExpect(jsonPath("$.model").value("jobtrack-local-v1"))
                .andExpect(jsonPath("$.promptVersion").value("resume-local-v1"))
                .andExpect(jsonPath("$.suggestions", hasSize(1)))
                .andReturn().getResponse().getContentAsString();
        long analysisId = objectMapper.readTree(first).get("id").asLong();

        mockMvc.perform(post("/api/resumes/" + resumeId + "/analysis")
                        .header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.cached").value(true))
                .andExpect(jsonPath("$.inputTokens").value(0));
        mockMvc.perform(get("/api/resumes/" + resumeId + "/analysis").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].id").value(analysisId));

        JsonNode bob = registerRandomUser();
        String bobToken = bearer(bob);
        mockMvc.perform(get("/api/resumes/" + resumeId + "/analysis").header("Authorization", bobToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/resumes/" + resumeId + "/analysis").header("Authorization", bobToken)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/resumes/" + resumeId).header("Authorization", token)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/resumes/" + resumeId + "/analysis").header("Authorization", token)).andExpect(status().isNotFound());
    }

    @Test
    void analysisRequiresAuthenticationAndValidRequestLengths() throws Exception {
        mockMvc.perform(post("/api/resumes/1/analysis").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        JsonNode user = registerRandomUser();
        long resumeId = upload(bearer(user));
        mockMvc.perform(post("/api/resumes/" + resumeId + "/analysis")
                        .header("Authorization", bearer(user)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("targetRole", "x".repeat(161)))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("targetRole"));
    }

    private long upload(String token) throws Exception {
        String body = mockMvc.perform(multipart("/api/resumes")
                        .file(new MockMultipartFile("file", "analysis.pdf", MediaType.APPLICATION_PDF_VALUE,
                                ResumePdfFixtures.validPdf()))
                        .header("Authorization", token))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }
}
