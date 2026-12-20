package com.jobtrack.notification.email;

import com.fasterxml.jackson.databind.JsonNode;
import com.jobtrack.application.entity.ApplicationStatus;
import com.jobtrack.application.service.ApplicationService;
import com.jobtrack.exception.BadRequestException;
import com.jobtrack.exception.ConflictException;
import com.jobtrack.exception.NotFoundException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class EmailTrackingService {
    private static final Logger log = LoggerFactory.getLogger(EmailTrackingService.class);
    private final JdbcTemplate jdbc;
    private final ApplicationService applications;
    private final GmailTokenCipher cipher;
    private final EmailStatusClassifier classifier;
    private final RestClient rest;
    private final boolean enabled;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;

    public EmailTrackingService(JdbcTemplate jdbc, ApplicationService applications, GmailTokenCipher cipher,
                                EmailStatusClassifier classifier,
                                RestClient.Builder restBuilder,
                                @Value("${app.email.gmail.enabled:false}") boolean enabled,
                                @Value("${app.email.gmail.client-id:}") String clientId,
                                @Value("${app.email.gmail.client-secret:}") String clientSecret,
                                @Value("${app.email.gmail.redirect-uri:http://localhost:8080/api/email/gmail/callback}") String redirectUri) {
        this.jdbc = jdbc; this.applications = applications; this.cipher = cipher; this.classifier = classifier;
        org.springframework.http.client.SimpleClientHttpRequestFactory requestFactory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(java.time.Duration.ofSeconds(5));
        requestFactory.setReadTimeout(java.time.Duration.ofSeconds(15));
        this.rest = restBuilder.clone().requestFactory(requestFactory).build();
        this.enabled = enabled; this.clientId = clientId; this.clientSecret = clientSecret; this.redirectUri = redirectUri;
    }

    public GmailConnectResponse connect(long userId) {
        requireGmailConfig();
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        jdbc.update("INSERT INTO gmail_connections(user_id,state_hash,state_expires_at,created_at,updated_at) VALUES(?,?,?,?,?) "
                        + "ON DUPLICATE KEY UPDATE state_hash=VALUES(state_hash),state_expires_at=VALUES(state_expires_at),updated_at=VALUES(updated_at)",
                userId, sha256(state), java.sql.Timestamp.from(now.plus(10, ChronoUnit.MINUTES)), java.sql.Timestamp.from(now), java.sql.Timestamp.from(now));
        String url = UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
                .queryParam("client_id", clientId).queryParam("redirect_uri", redirectUri).queryParam("response_type", "code")
                .queryParam("scope", "https://www.googleapis.com/auth/gmail.readonly")
                .queryParam("access_type", "offline").queryParam("prompt", "consent").queryParam("state", state)
                .build().encode().toUriString();
        return new GmailConnectResponse(url);
    }

    public GmailConnectionStatus callback(String code, String state) {
        requireGmailConfig();
        if (code == null || code.isBlank() || state == null || state.isBlank()) throw new BadRequestException("Gmail authorization was incomplete");
        Long userId;
        try {
            userId = jdbc.queryForObject("SELECT user_id FROM gmail_connections WHERE state_hash=? AND state_expires_at>?",
                    Long.class, sha256(state), java.sql.Timestamp.from(Instant.now()));
        } catch (EmptyResultDataAccessException ex) { throw new BadRequestException("Gmail authorization expired; connect again"); }
        jdbc.update("UPDATE gmail_connections SET state_hash=NULL,state_expires_at=NULL,updated_at=? WHERE user_id=?",
                java.sql.Timestamp.from(Instant.now()), userId);
        JsonNode token = postForm("https://oauth2.googleapis.com/token", tokenForm(code));
        String access = token.path("access_token").asText("");
        String refresh = token.path("refresh_token").asText("");
        if (access.isBlank() || refresh.isBlank()) throw new ConflictException("Google did not return an offline refresh token. Reconnect and approve offline access.");
        long expiresIn = Math.max(60, token.path("expires_in").asLong(3600));
        Instant now = Instant.now();
        jdbc.update("UPDATE gmail_connections SET access_token_ciphertext=?,refresh_token_ciphertext=?,access_expires_at=?,last_sync_at=NULL,updated_at=? WHERE user_id=?",
                cipher.encrypt(access), cipher.encrypt(refresh), java.sql.Timestamp.from(now.plusSeconds(expiresIn)), java.sql.Timestamp.from(now), userId);
        return status(userId);
    }

    public GmailConnectionStatus status(long userId) {
        List<GmailConnectionStatus> rows = jdbc.query("SELECT refresh_token_ciphertext,last_sync_at FROM gmail_connections WHERE user_id=?",
                (rs, row) -> new GmailConnectionStatus(rs.getString("refresh_token_ciphertext") != null,
                        rs.getTimestamp("last_sync_at") == null ? null : rs.getTimestamp("last_sync_at").toInstant()), userId);
        return rows.isEmpty() ? new GmailConnectionStatus(false, null) : rows.getFirst();
    }

    public void disconnect(long userId) { jdbc.update("DELETE FROM gmail_connections WHERE user_id=?", userId); }

    public EmailStatusSuggestion scanPasted(long userId, EmailScanRequest request) {
        String subject = clean(request.subject(), 250);
        String sender = clean(request.sender(), 255);
        String body = clean(request.body(), 20000);
        return createSuggestion(userId, sha256("paste:" + subject + "\n" + sender + "\n" + body), subject, sender, body);
    }

    public List<EmailStatusSuggestion> pending(long userId) {
        return jdbc.query("SELECT id,application_id,company,suggested_status,rule_reason,created_at FROM email_status_suggestions WHERE user_id=? AND resolved_at IS NULL ORDER BY created_at DESC,id DESC",
                SUGGESTION_ROW, userId);
    }

    @Transactional
    public void accept(long userId, long suggestionId) {
        EmailStatusSuggestion suggestion = findPending(userId, suggestionId);
        applications.changeStatus(userId, suggestion.applicationId(), suggestion.suggestedStatus());
        jdbc.update("UPDATE email_status_suggestions SET resolved_at=?,accepted=TRUE WHERE id=? AND user_id=? AND resolved_at IS NULL",
                java.sql.Timestamp.from(Instant.now()), suggestionId, userId);
    }

    @Transactional
    public void dismiss(long userId, long suggestionId) {
        findPending(userId, suggestionId);
        jdbc.update("UPDATE email_status_suggestions SET resolved_at=?,accepted=FALSE WHERE id=? AND user_id=? AND resolved_at IS NULL",
                java.sql.Timestamp.from(Instant.now()), suggestionId, userId);
    }

    public int syncConnectedUsers() {
        if (!enabled) return 0;
        List<Long> users = jdbc.query("SELECT user_id FROM gmail_connections WHERE refresh_token_ciphertext IS NOT NULL ORDER BY user_id",
                (rs, row) -> rs.getLong(1));
        int synced = 0;
        for (long userId : users) {
            try { syncUser(userId); synced++; }
            catch (RuntimeException ex) { log.warn("Gmail sync failed for userId={} type={}", userId, ex.getClass().getSimpleName()); }
        }
        return synced;
    }

    private void syncUser(long userId) {
        Map<String, Object> stored = jdbc.queryForMap("SELECT access_token_ciphertext,refresh_token_ciphertext,access_expires_at FROM gmail_connections WHERE user_id=?", userId);
        String accessCipher = (String) stored.get("access_token_ciphertext");
        java.sql.Timestamp expiry = (java.sql.Timestamp) stored.get("access_expires_at");
        String access = accessCipher != null && expiry != null && expiry.toInstant().isAfter(Instant.now().plusSeconds(60))
                ? cipher.decrypt(accessCipher) : refreshAccess(userId, cipher.decrypt((String) stored.get("refresh_token_ciphertext")));
        JsonNode list = rest.get().uri("https://gmail.googleapis.com/gmail/v1/users/me/messages?q=newer_than%3A7d&maxResults=25")
                .headers(h -> h.setBearerAuth(access)).retrieve().body(JsonNode.class);
        JsonNode messages = list == null ? null : list.path("messages");
        if (messages != null && messages.isArray()) {
            for (JsonNode message : messages) {
                String id = message.path("id").asText("");
                if (id.isBlank()) continue;
                JsonNode full = rest.get().uri("https://gmail.googleapis.com/gmail/v1/users/me/messages/{id}?format=metadata&metadataHeaders=Subject&metadataHeaders=From", id)
                        .headers(h -> h.setBearerAuth(access)).retrieve().body(JsonNode.class);
                String subject = header(full, "Subject");
                String sender = header(full, "From");
                String snippet = full == null ? "" : full.path("snippet").asText("");
                try { createSuggestion(userId, sha256("gmail:" + id), subject, sender, snippet); }
                catch (BadRequestException ignored) { /* unrelated or ambiguous mail is intentionally ignored */ }
            }
        }
        jdbc.update("UPDATE gmail_connections SET last_sync_at=?,updated_at=? WHERE user_id=?",
                java.sql.Timestamp.from(Instant.now()), java.sql.Timestamp.from(Instant.now()), userId);
    }

    private String refreshAccess(long userId, String refreshToken) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", clientId); form.add("client_secret", clientSecret); form.add("refresh_token", refreshToken); form.add("grant_type", "refresh_token");
        JsonNode token = postForm("https://oauth2.googleapis.com/token", form);
        String access = token.path("access_token").asText("");
        if (access.isBlank()) throw new ConflictException("Google access token could not be refreshed");
        long expiresIn = Math.max(60, token.path("expires_in").asLong(3600));
        Instant now = Instant.now();
        jdbc.update("UPDATE gmail_connections SET access_token_ciphertext=?,access_expires_at=?,updated_at=? WHERE user_id=?",
                cipher.encrypt(access), java.sql.Timestamp.from(now.plusSeconds(expiresIn)), java.sql.Timestamp.from(now), userId);
        return access;
    }

    private EmailStatusSuggestion createSuggestion(long userId, String messageHash, String subject, String sender, String content) {
        EmailStatusClassifier.Classification classification = classifier.classify(subject, content)
                .orElseThrow(() -> new BadRequestException("No supported application-status signal was found in this email"));
        String text = ((subject == null ? "" : subject) + " " + (content == null ? "" : content)).toLowerCase(java.util.Locale.ROOT);
        ApplicationStatus status = classification.status();
        List<Map<String, Object>> candidates = jdbc.queryForList("SELECT id,company FROM job_applications WHERE user_id=? AND archived_at IS NULL ORDER BY id", userId);
        String combined = (text + " " + (sender == null ? "" : sender.toLowerCase(java.util.Locale.ROOT)));
        List<Map<String, Object>> matches = candidates.stream().filter(row -> companyMatches(String.valueOf(row.get("company")), combined, sender)).toList();
        if (matches.size() != 1) throw new BadRequestException(matches.isEmpty()
                ? "Could not match this email to one active application" : "Email matched more than one application; no suggestion was created");
        long applicationId = ((Number) matches.getFirst().get("id")).longValue();
        String company = String.valueOf(matches.getFirst().get("company"));
        String reason = "Rule matched the " + classification.signal() + " signal; confirm before updating the application.";
        jdbc.update("INSERT IGNORE INTO email_status_suggestions(user_id,application_id,source_message_hash,company,suggested_status,rule_reason,created_at) VALUES(?,?,?,?,?,?,?)",
                userId, applicationId, messageHash, company, status.name(), reason, java.sql.Timestamp.from(Instant.now()));
        try { return jdbc.queryForObject("SELECT id,application_id,company,suggested_status,rule_reason,created_at FROM email_status_suggestions WHERE user_id=? AND source_message_hash=?", SUGGESTION_ROW, userId, messageHash); }
        catch (EmptyResultDataAccessException ex) { throw new IllegalStateException("Suggestion insert could not be read", ex); }
    }

    private EmailStatusSuggestion findPending(long userId, long id) {
        try { return jdbc.queryForObject("SELECT id,application_id,company,suggested_status,rule_reason,created_at FROM email_status_suggestions WHERE user_id=? AND id=? AND resolved_at IS NULL", SUGGESTION_ROW, userId, id); }
        catch (EmptyResultDataAccessException ex) { throw new NotFoundException("Pending email suggestion not found"); }
    }

    private JsonNode postForm(String url, MultiValueMap<String, String> form) {
        try { return rest.post().uri(url).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(JsonNode.class); }
        catch (RestClientException ex) { throw new ConflictException("Google authorization service is temporarily unavailable"); }
    }

    private MultiValueMap<String, String> tokenForm(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code); form.add("client_id", clientId); form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri); form.add("grant_type", "authorization_code"); return form;
    }

    private void requireGmailConfig() {
        if (!enabled || clientId.isBlank() || clientSecret.isBlank()) throw new ConflictException("Gmail integration is not configured");
        try { cipher.validateKey(); }
        catch (IllegalStateException ex) { throw new ConflictException("Gmail token encryption key is missing or invalid"); }
    }

    private static String header(JsonNode message, String name) {
        if (message == null) return "";
        JsonNode headers = message.at("/payload/headers");
        if (headers.isArray()) for (JsonNode header : headers) if (header.path("name").asText("").equalsIgnoreCase(name)) return header.path("value").asText("");
        return "";
    }

    private static boolean companyMatches(String company, String text, String sender) {
        String normalized = normalize(company);
        if (normalized.length() >= 3 && text.contains(normalized)) return true;
        if (sender == null) return false;
        java.util.regex.Matcher email = java.util.regex.Pattern.compile("@([A-Za-z0-9.-]+)").matcher(sender);
        if (!email.find()) return false;
        String domain = email.group(1).toLowerCase(java.util.Locale.ROOT).replaceAll("\\.(com|net|org|io|co|in|ai)(\\.[a-z]{2})?$", "");
        String companyToken = normalized.split(" ")[0];
        return domain.contains(companyToken) || companyToken.contains(domain);
    }

    private static String normalize(String value) { return value.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim(); }
    private static String clean(String value, int max) { return value == null ? "" : value.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "").substring(0, Math.min(max, value.length())); }
    private static String sha256(String value) {
        try { return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 is unavailable", ex); }
    }

    private static final RowMapper<EmailStatusSuggestion> SUGGESTION_ROW = (rs, row) -> new EmailStatusSuggestion(
            rs.getLong("id"), rs.getLong("application_id"), rs.getString("company"),
            ApplicationStatus.valueOf(rs.getString("suggested_status")), rs.getString("rule_reason"), rs.getTimestamp("created_at").toInstant());
}
