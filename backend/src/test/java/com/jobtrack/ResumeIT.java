package com.jobtrack;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

class ResumeIT extends AbstractIntegrationTest {

    @Test
    void uploadListGetSetPrimaryAndDeleteResume() throws Exception {
        JsonNode auth = registerRandomUser();
        String token = bearer(auth);
        String firstBody = upload(token, "backend-resume.pdf", ResumePdfFixtures.validPdf())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.primary").value(true))
                .andExpect(jsonPath("$.parsed.skills").isArray())
                .andExpect(jsonPath("$.parsed.skills", org.hamcrest.Matchers.hasItem("Java")))
                .andExpect(jsonPath("$.parsed.estimatedYearsExperience").value(4))
                .andExpect(jsonPath("$.parsed.education[0]").value("Bachelor of Computer Science"))
                .andExpect(jsonPath("$.parsed.contactStrippedPreview", org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alex@example.invalid"))))
                .andReturn().getResponse().getContentAsString();
        long firstId = objectMapper.readTree(firstBody).get("id").asLong();

        String secondBody = upload(token, "another-resume.pdf", ResumePdfFixtures.textPdf("Developer", "Skills:", "Java and Docker"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.primary").value(false))
                .andReturn().getResponse().getContentAsString();
        long secondId = objectMapper.readTree(secondBody).get("id").asLong();

        mockMvc.perform(get("/api/resumes").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        mockMvc.perform(get("/api/resumes/" + firstId).header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.originalFilename").value("backend-resume.pdf"));
        mockMvc.perform(post("/api/resumes/" + secondId + "/primary").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.primary").value(true));
        mockMvc.perform(get("/api/resumes").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.primary == true)]", hasSize(1)));

        mockMvc.perform(delete("/api/resumes/" + firstId).header("Authorization", token)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/resumes/" + firstId).header("Authorization", token)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/resumes/999999999").header("Authorization", token)).andExpect(status().isNotFound());
    }

    @Test
    void uploadRejectsWrongExtensionBadMagicEncryptedCorruptAndOversizedPageCount() throws Exception {
        String token = bearer(registerRandomUser());
        upload(token, "resume.docx", ResumePdfFixtures.validPdf()).andExpect(status().isBadRequest());
        upload(token, "resume.pdf", "not a PDF".getBytes(java.nio.charset.StandardCharsets.UTF_8)).andExpect(status().isBadRequest());
        upload(token, "encrypted.pdf", ResumePdfFixtures.encryptedPdf()).andExpect(status().isBadRequest());
        upload(token, "corrupt.pdf", "%PDF-corrupt".getBytes(java.nio.charset.StandardCharsets.UTF_8)).andExpect(status().isBadRequest());
        upload(token, "eleven-pages.pdf", ResumePdfFixtures.manyPagePdf()).andExpect(status().isBadRequest());
    }

    @Test
    void resumeEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/resumes")).andExpect(status().isUnauthorized());
        mockMvc.perform(multipart("/api/resumes").file(new MockMultipartFile("file", "resume.pdf", "application/pdf", ResumePdfFixtures.validPdf())))
                .andExpect(status().isUnauthorized());
    }

    private org.springframework.test.web.servlet.ResultActions upload(String token, String filename, byte[] bytes) throws Exception {
        return mockMvc.perform(multipart("/api/resumes")
                .file(new MockMultipartFile("file", filename, MediaType.APPLICATION_PDF_VALUE, bytes))
                .header("Authorization", token));
    }
}
