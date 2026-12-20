package com.jobtrack.security;

import com.jobtrack.user.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    public enum TokenType { ACCESS, REFRESH }

    public record ParsedToken(Long userId, String email, String tokenId, Instant expiresAt) { }

    private static final String CLAIM_TYPE = "type";
    private static final String CLAIM_EMAIL = "email";
    private static final String DEV_SECRET_PREFIX = "dev-only-";

    private final SecretKey key;
    private final JwtProperties props;

    public JwtService(JwtProperties props, Environment env) {
        String secret = props.secret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must be set and at least 32 characters long");
        }
        if (secret.startsWith(DEV_SECRET_PREFIX) && !env.acceptsProfiles(Profiles.of("dev", "test"))) {
            throw new IllegalStateException(
                    "The development JWT_SECRET placeholder may only be used with the dev profile. Set a real JWT_SECRET.");
        }
        this.props = props;
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String generateAccessToken(User user) {
        return build(user, TokenType.ACCESS, Duration.ofMinutes(props.accessTtlMinutes()));
    }

    public String generateRefreshToken(User user) {
        return build(user, TokenType.REFRESH, Duration.ofDays(props.refreshTtlDays()));
    }

    public long accessTtlSeconds() {
        return Duration.ofMinutes(props.accessTtlMinutes()).toSeconds();
    }

    /** Returns the token's subject only if the signature is valid, it is not expired, and it has the expected type. */
    public Optional<ParsedToken> parse(String token, TokenType expected) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            if (!expected.name().equals(claims.get(CLAIM_TYPE, String.class))) {
                return Optional.empty();
            }
            return Optional.of(new ParsedToken(Long.valueOf(claims.getSubject()), claims.get(CLAIM_EMAIL, String.class),
                    claims.getId(), claims.getExpiration().toInstant()));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private String build(User user, TokenType type, Duration ttl) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim(CLAIM_EMAIL, user.getEmail())
                .claim(CLAIM_TYPE, type.name())
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(key)
                .compact();
    }
}
