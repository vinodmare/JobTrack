package com.jobtrack.config;

import jakarta.annotation.PostConstruct;
import java.util.Base64;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Fails startup for unsafe or incomplete prod configuration without printing secret values. */
@Component
@Profile("prod")
public class ProductionSecretsValidator {
    private final Environment environment;
    public ProductionSecretsValidator(Environment environment) { this.environment = environment; }

    @PostConstruct
    void validate() {
        required("DB_URL"); required("DB_USERNAME"); required("DB_PASSWORD"); required("REDIS_PASSWORD");
        required("JWT_SECRET"); required("RESUME_S3_BUCKET"); required("AWS_REGION");
        required("REDIS_HOST"); required("REDIS_PORT"); required("REDIS_SSL_ENABLED");
        String jwt = environment.getProperty("JWT_SECRET", "");
        if (jwt.length() < 32 || jwt.startsWith("dev-only-")) fail("JWT_SECRET must be a real secret of at least 32 characters");
        String origins = environment.getProperty("CORS_ALLOWED_ORIGINS", "");
        if (origins.isBlank() || origins.contains("localhost") || origins.contains("127.0.0.1")) fail("CORS_ALLOWED_ORIGINS must list HTTPS production origins");
        if (!Boolean.parseBoolean(environment.getProperty("REDIS_SSL_ENABLED", "false"))) fail("REDIS_SSL_ENABLED must be true in prod");
        if (!Boolean.parseBoolean(environment.getProperty("REDIS_CACHE_ENABLED", "true"))) fail("REDIS_CACHE_ENABLED must be true in prod");
        if (Boolean.parseBoolean(environment.getProperty("MAIL_ENABLED", "false"))) {
            required("MAIL_HOST"); required("MAIL_USERNAME"); required("MAIL_PASSWORD"); required("MAIL_FROM");
            if (!Boolean.parseBoolean(environment.getProperty("MAIL_SMTP_STARTTLS", "false"))) fail("MAIL_SMTP_STARTTLS must be true in prod");
        }
        if (Boolean.parseBoolean(environment.getProperty("GMAIL_ENABLED", "false"))) {
            required("GMAIL_CLIENT_ID"); required("GMAIL_CLIENT_SECRET"); required("GMAIL_TOKEN_ENCRYPTION_KEY");
            String key = environment.getProperty("GMAIL_TOKEN_ENCRYPTION_KEY", "");
            try { if (Base64.getDecoder().decode(key).length != 32) fail("GMAIL_TOKEN_ENCRYPTION_KEY must decode to 32 bytes"); }
            catch (IllegalArgumentException ex) { fail("GMAIL_TOKEN_ENCRYPTION_KEY must be base64 encoded"); }
            if (!environment.getProperty("GMAIL_REDIRECT_URI", "").startsWith("https://")) fail("GMAIL_REDIRECT_URI must use HTTPS in prod");
        }
    }

    private void required(String name) { if (environment.getProperty(name) == null || environment.getProperty(name).isBlank()) fail(name + " is required in prod"); }
    private static void fail(String message) { throw new IllegalStateException(message); }
}
