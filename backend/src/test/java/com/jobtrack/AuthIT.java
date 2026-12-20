package com.jobtrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import com.fasterxml.jackson.databind.JsonNode;
import com.jobtrack.user.entity.User;
import com.jobtrack.user.repository.UserRepository;
import com.jobtrack.user.repository.RefreshTokenRepository;
import com.jobtrack.user.service.RefreshTokenHasher;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import java.nio.file.Files;
import java.nio.file.Path;

class AuthIT extends AbstractIntegrationTest {

    @Autowired UserRepository users;
    @Autowired RefreshTokenRepository refreshTokens;
    @Value("${app.jwt.secret}") String jwtSecret;
    @Value("${app.resume.storage.local-root}") String resumeStorageRoot;

    @Test
    void registerReturnsTokensAndUserWithoutPasswordData() throws Exception {
        String email = uniqueEmail();
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Ada", "email", email, "password", "Password123!"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(content().string(not(containsString("password"))));
    }

    @Test
    void passwordIsStoredAsBcryptHash() throws Exception {
        String email = uniqueEmail();
        register("Ada", email, "Password123!");
        User stored = users.findByEmail(email).orElseThrow();
        assertThat(stored.getPasswordHash()).startsWith("$2").isNotEqualTo("Password123!");
    }

    @Test
    void duplicateEmailIsRejectedCaseInsensitivelyWith409AndStandardErrorShape() throws Exception {
        String email = uniqueEmail();
        register("Ada", email, "Password123!");
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Other", "email", email.toUpperCase(), "password", "Password123!"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    void registerValidationReportsFieldErrors() throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "", "email", "not-an-email", "password", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("email")))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("password")))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("name")));
    }

    @Test
    void malformedJsonReturns400InStandardShape() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors", hasSize(0)));
    }

    @Test
    void loginSucceedsWithCorrectCredentialsAndIgnoresEmailCase() throws Exception {
        String email = uniqueEmail();
        register("Ada", email, "Password123!");
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email.toUpperCase(), "password", "Password123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value(email));
    }

    @Test
    void loginFailsWith401ForWrongPasswordAndForUnknownEmail() throws Exception {
        String email = uniqueEmail();
        register("Ada", email, "Password123!");
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", "WrongPassword!"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", uniqueEmail(), "password", "Password123!"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void meRequiresAuthenticationAndReturnsCurrentUser() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        JsonNode auth = registerRandomUser();
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(auth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(auth.get("user").get("email").asText()));
    }

    @Test
    void garbageAndExpiredAccessTokensAreRejected() throws Exception {
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());

        JsonNode auth = registerRandomUser();
        String expired = Jwts.builder()
                .subject(auth.get("user").get("id").asText())
                .claim("type", "ACCESS")
                .issuedAt(new Date(System.currentTimeMillis() - 3_600_000))
                .expiration(new Date(System.currentTimeMillis() - 1_000))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() throws Exception {
        JsonNode auth = registerRandomUser();
        String forged = Jwts.builder()
                .subject(auth.get("user").get("id").asText())
                .claim("type", "ACCESS")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor("a-completely-different-secret-of-32+chars!!".getBytes(StandardCharsets.UTF_8)))
                .compact();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + forged))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshIssuesWorkingNewTokensFromARefreshToken() throws Exception {
        JsonNode auth = registerRandomUser();
        String body = mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", auth.get("refreshToken").asText()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        JsonNode refreshed = objectMapper.readTree(body);
        assertThat(refreshed.get("accessToken").asText()).isNotEqualTo(auth.get("accessToken").asText());
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(refreshed)))
                .andExpect(status().isOk());
    }

    @Test
    void refreshTokensAreStoredAsHashesAndRotateExactlyOnce() throws Exception {
        JsonNode auth = registerRandomUser();
        String oldToken = auth.get("refreshToken").asText();
        var stored = refreshTokens.findByTokenHashAndUserId(RefreshTokenHasher.sha256(oldToken),
                auth.get("user").get("id").asLong()).orElseThrow();
        assertThat(stored.getTokenHash()).hasSize(64).isNotEqualTo(oldToken);

        JsonNode rotated = objectMapper.readTree(mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("refreshToken", oldToken))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(rotated.get("refreshToken").asText()).isNotEqualTo(oldToken);
        assertThat(refreshTokens.findByTokenHashAndUserId(RefreshTokenHasher.sha256(oldToken),
                auth.get("user").get("id").asLong()).orElseThrow().getRevokedAt()).isNotNull();
    }

    @Test
    void replayingAnOldRefreshTokenRevokesItsWholeFamily() throws Exception {
        JsonNode auth = registerRandomUser();
        String oldToken = auth.get("refreshToken").asText();
        JsonNode rotated = objectMapper.readTree(mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("refreshToken", oldToken))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", oldToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Refresh token reuse detected. Sign in again."));
        mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", rotated.get("refreshToken").asText()))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesOnlyTheCallersCurrentRefreshSession() throws Exception {
        JsonNode auth = registerRandomUser();
        JsonNode otherSession = objectMapper.readTree(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", auth.get("user").get("email").asText(), "password", "Password123!"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        mockMvc.perform(post("/api/auth/logout").header("Authorization", bearer(auth))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", auth.get("refreshToken").asText()))))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", auth.get("refreshToken").asText()))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", otherSession.get("refreshToken").asText()))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", "anything"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutAllRevokesEveryRefreshSessionForTheUser() throws Exception {
        JsonNode first = registerRandomUser();
        JsonNode second = objectMapper.readTree(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", first.get("user").get("email").asText(), "password", "Password123!"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        mockMvc.perform(post("/api/auth/logout-all").header("Authorization", bearer(first)))
                .andExpect(status().isNoContent());
        for (JsonNode session : new JsonNode[] {first, second}) {
            mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("refreshToken", session.get("refreshToken").asText()))))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void loginThrottleLimitsRepeatedFailuresForOneIpAndEmail() throws Exception {
        String email = uniqueEmail();
        register("Ada", email, "Password123!");
        for (int attempt = 0; attempt < 5; attempt++) {
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("email", email, "password", "WrongPassword!"))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", "Password123!"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    void passwordPolicyRequiresTwelveCharactersAndAtMostSeventyTwoUtf8Bytes() throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Ada", "email", uniqueEmail(), "password", "Password123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem("password")));
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Ada", "email", uniqueEmail(), "password", "é".repeat(40)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
    }

    @Test
    void tokenTypesCannotBeSwapped() throws Exception {
        JsonNode auth = registerRandomUser();
        // access token used as refresh token
        mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", auth.get("accessToken").asText()))))
                .andExpect(status().isUnauthorized());
        // refresh token used as bearer access token
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + auth.get("refreshToken").asText()))
                .andExpect(status().isUnauthorized());
        // garbage refresh token
        mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", "garbage"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deletingAccountAfterPasswordConfirmationRemovesResumesAndCascadesRows() throws Exception {
        JsonNode auth = registerRandomUser();
        String token = bearer(auth);
        long userId = auth.get("user").get("id").asLong();
        long appId = createApplication(auth, "Private Corp", "Engineer", "APPLIED").get("id").asLong();
        mockMvc.perform(multipart("/api/resumes")
                        .file(new MockMultipartFile("file", "private.pdf", MediaType.APPLICATION_PDF_VALUE, ResumePdfFixtures.validPdf()))
                        .header("Authorization", token))
                .andExpect(status().isCreated());

        Path userDirectory = Path.of(resumeStorageRoot).resolve(Long.toString(userId));
        try (var files = Files.list(userDirectory)) {
            assertThat(files.count()).isEqualTo(1);
        }
        mockMvc.perform(delete("/api/auth/account").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("password", "wrong-password"))))
                .andExpect(status().isUnauthorized());
        assertThat(users.findById(userId)).isPresent();

        mockMvc.perform(delete("/api/auth/account").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("password", "Password123!"))))
                .andExpect(status().isNoContent());

        assertThat(users.findById(userId)).isEmpty();
        assertThat(Files.exists(userDirectory)).isFalse();
        mockMvc.perform(get("/api/applications/" + appId).header("Authorization", token)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/resumes").header("Authorization", token)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", auth.get("refreshToken").asText()))))
                .andExpect(status().isUnauthorized());
    }
}
