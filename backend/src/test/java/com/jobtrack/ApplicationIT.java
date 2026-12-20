package com.jobtrack;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class ApplicationIT extends AbstractIntegrationTest {

    private Map<String, Object> validBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("company", "Acme");
        body.put("roleTitle", "Backend Engineer");
        body.put("status", "APPLIED");
        body.put("jobUrl", "https://example.com/jobs/1");
        body.put("location", "Remote");
        body.put("salaryMin", 80000);
        body.put("salaryMax", 100000);
        body.put("appliedDate", "2026-01-15");
        body.put("nextFollowUpDate", "2026-01-22");
        body.put("notes", "Referred");
        body.put("tags", List.of("Java", "Referral"));
        body.put("source", "MANUAL");
        return body;
    }

    @Test
    void protectedEndpointsReturn401WithoutToken() throws Exception {
        mockMvc.perform(get("/api/applications")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/applications").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/applications/stats")).andExpect(status().isUnauthorized());
    }

    @Test
    void createReturns201WithAllFields() throws Exception {
        JsonNode auth = registerRandomUser();
        mockMvc.perform(post("/api/applications").header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON).content(json(validBody())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.company").value("Acme"))
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.salaryMin").value(80000))
                .andExpect(jsonPath("$.appliedDate").value("2026-01-15"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.source").value("MANUAL"))
                .andExpect(jsonPath("$.tags", hasSize(2)))
                .andExpect(jsonPath("$.userId").doesNotExist());   // DTO, not the entity
    }

    @Test
    void createValidationReportsFieldErrors() throws Exception {
        JsonNode auth = registerRandomUser();
        mockMvc.perform(post("/api/applications").header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("company", " "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("company")))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("roleTitle")))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("status")));
    }

    @Test
    void salaryRangeAndUrlAreValidated() throws Exception {
        JsonNode auth = registerRandomUser();
        Map<String, Object> badSalary = validBody();
        badSalary.put("salaryMin", 200);
        badSalary.put("salaryMax", 100);
        mockMvc.perform(post("/api/applications").header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON).content(json(badSalary)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("salaryMax")));

        Map<String, Object> badUrl = validBody();
        badUrl.put("jobUrl", "javascript:alert(1)");
        mockMvc.perform(post("/api/applications").header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON).content(json(badUrl)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("jobUrl")));
    }

    @Test
    void invalidStatusValueIsA400NotA500() throws Exception {
        JsonNode auth = registerRandomUser();
        Map<String, Object> body = validBody();
        body.put("status", "NOT_A_STATUS");
        mockMvc.perform(post("/api/applications").header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void getUpdateStatusPatchAndDeleteLifecycle() throws Exception {
        JsonNode auth = registerRandomUser();
        long id = createApplication(auth, "Acme", "Dev", "WISHLIST").get("id").asLong();

        mockMvc.perform(get("/api/applications/" + id).header("Authorization", bearer(auth)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.company").value("Acme"));

        Map<String, Object> changed = validBody();
        changed.put("company", "Acme Renamed");
        changed.put("status", "SCREENING");
        mockMvc.perform(put("/api/applications/" + id).header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON).content(json(changed)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.company").value("Acme Renamed"))
                .andExpect(jsonPath("$.status").value("SCREENING"));

        mockMvc.perform(patch("/api/applications/" + id + "/status").header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("status", "OFFER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OFFER"))
                .andExpect(jsonPath("$.company").value("Acme Renamed"));

        mockMvc.perform(patch("/api/applications/" + id + "/status").header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("status", "BOGUS"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/applications/" + id).header("Authorization", bearer(auth)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/applications/" + id).header("Authorization", bearer(auth)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void statusHistoryTagsAndSourceAreReturnedAndStatusChangesAreRecorded() throws Exception {
        JsonNode auth = registerRandomUser();
        Map<String, Object> body = validBody();
        body.put("company", "=Formula Corp");
        body.put("source", "EMAIL");
        body.put("tags", List.of("Java", "java", "Referral"));
        JsonNode created = objectMapper.readTree(mockMvc.perform(post("/api/applications")
                        .header("Authorization", bearer(auth)).contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.source").value("EMAIL"))
                .andExpect(jsonPath("$.tags", hasSize(2))).andReturn().getResponse().getContentAsString());
        long id = created.get("id").asLong();

        Map<String, Object> changed = validBody();
        changed.put("company", "=Formula Corp");
        changed.put("status", "INTERVIEW");
        mockMvc.perform(put("/api/applications/" + id).header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON).content(json(changed)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/applications/" + id + "/history").header("Authorization", bearer(auth)))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].fromStatus").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$[0].toStatus").value("APPLIED"))
                .andExpect(jsonPath("$[1].fromStatus").value("APPLIED"))
                .andExpect(jsonPath("$[1].toStatus").value("INTERVIEW"));

        String csv = mockMvc.perform(get("/api/applications/export.csv").header("Authorization", bearer(auth)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(csv).contains("'=Formula Corp");
    }

    @Test
    void followUpCannotPrecedeAppliedDate() throws Exception {
        JsonNode auth = registerRandomUser();
        Map<String, Object> body = validBody();
        body.put("appliedDate", "2026-03-20");
        body.put("nextFollowUpDate", "2026-03-19");
        mockMvc.perform(post("/api/applications").header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON).content(json(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("nextFollowUpDate")));
    }

    @Test
    void archiveHidesApplicationButRestoreRetainsHistoryAndTags() throws Exception {
        JsonNode auth = registerRandomUser();
        long id = createApplication(auth, "Archive Me", "Engineer", "APPLIED").get("id").asLong();
        mockMvc.perform(delete("/api/applications/" + id).header("Authorization", bearer(auth)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/applications/" + id).header("Authorization", bearer(auth)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/applications/archived").header("Authorization", bearer(auth)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].company").value("Archive Me"));
        mockMvc.perform(post("/api/applications/" + id + "/restore").header("Authorization", bearer(auth)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archivedAt").value(org.hamcrest.Matchers.nullValue()));
        mockMvc.perform(get("/api/applications/" + id + "/history").header("Authorization", bearer(auth)))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void missingIdReturns404() throws Exception {
        JsonNode auth = registerRandomUser();
        mockMvc.perform(get("/api/applications/999999999").header("Authorization", bearer(auth)))
                .andExpect(status().isNotFound());
    }

    @Test
    void listPaginates() throws Exception {
        JsonNode auth = registerRandomUser();
        for (int i = 1; i <= 5; i++) {
            createApplication(auth, "Company " + i, "Role", "APPLIED");
        }
        mockMvc.perform(get("/api/applications").param("size", "2").param("page", "0").header("Authorization", bearer(auth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.page").value(0));
        mockMvc.perform(get("/api/applications").param("size", "2").param("page", "2").header("Authorization", bearer(auth)))
                .andExpect(jsonPath("$.content", hasSize(1)));
    }

    @Test
    void listFiltersByStatus() throws Exception {
        JsonNode auth = registerRandomUser();
        createApplication(auth, "A", "r", "APPLIED");
        createApplication(auth, "B", "r", "OFFER");
        createApplication(auth, "C", "r", "OFFER");
        mockMvc.perform(get("/api/applications").param("status", "OFFER").header("Authorization", bearer(auth)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].status", everyItem(is("OFFER"))));
    }

    @Test
    void listSearchesCompanyOrRoleCaseInsensitivelyAndTreatsWildcardsLiterally() throws Exception {
        JsonNode auth = registerRandomUser();
        createApplication(auth, "Globex Corporation", "Java Developer", "APPLIED");
        createApplication(auth, "Initech", "Platform Engineer", "APPLIED");
        mockMvc.perform(get("/api/applications").param("q", "GLOBEX").header("Authorization", bearer(auth)))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].company").value("Globex Corporation"));
        mockMvc.perform(get("/api/applications").param("q", "platform").header("Authorization", bearer(auth)))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].company").value("Initech"));
        mockMvc.perform(get("/api/applications").param("q", "%").header("Authorization", bearer(auth)))
                .andExpect(jsonPath("$.content", hasSize(0)));
        mockMvc.perform(get("/api/applications").param("q", "nomatch").header("Authorization", bearer(auth)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void listCombinesStatusAndSearch() throws Exception {
        JsonNode auth = registerRandomUser();
        createApplication(auth, "Acme", "Dev", "APPLIED");
        createApplication(auth, "Acme", "Dev", "OFFER");
        mockMvc.perform(get("/api/applications").param("q", "acme").param("status", "OFFER")
                        .header("Authorization", bearer(auth)))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].status").value("OFFER"));
    }

    @Test
    void listSortsByWhitelistedField() throws Exception {
        JsonNode auth = registerRandomUser();
        createApplication(auth, "Bravo", "r", "APPLIED");
        createApplication(auth, "Alpha", "r", "APPLIED");
        createApplication(auth, "Charlie", "r", "APPLIED");
        mockMvc.perform(get("/api/applications").param("sort", "company,asc").header("Authorization", bearer(auth)))
                .andExpect(jsonPath("$.content[*].company", contains("Alpha", "Bravo", "Charlie")));
        mockMvc.perform(get("/api/applications").param("sort", "company,desc").header("Authorization", bearer(auth)))
                .andExpect(jsonPath("$.content[*].company", contains("Charlie", "Bravo", "Alpha")));
    }

    @Test
    void invalidListParametersReturn400() throws Exception {
        JsonNode auth = registerRandomUser();
        mockMvc.perform(get("/api/applications").param("sort", "passwordHash,asc").header("Authorization", bearer(auth)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/applications").param("sort", "company,sideways").header("Authorization", bearer(auth)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/applications").param("status", "NOPE").header("Authorization", bearer(auth)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/applications").param("size", "1000").header("Authorization", bearer(auth)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/applications").param("page", "-1").header("Authorization", bearer(auth)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void statsCountsPerStatusIncludingZeros() throws Exception {
        JsonNode auth = registerRandomUser();
        createApplication(auth, "A", "r", "APPLIED");
        createApplication(auth, "B", "r", "APPLIED");
        createApplication(auth, "C", "r", "OFFER");
        mockMvc.perform(get("/api/applications/stats").header("Authorization", bearer(auth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.byStatus.APPLIED").value(2))
                .andExpect(jsonPath("$.byStatus.OFFER").value(1))
                .andExpect(jsonPath("$.byStatus.REJECTED").value(0))
                .andExpect(jsonPath("$.byStatus.WISHLIST").value(0));
    }
}
