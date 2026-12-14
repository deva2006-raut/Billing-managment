package com.smartbiz.core.security;

import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.domain.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Signs and verifies short-lived HMAC-SHA256 JWT access tokens.
 */
@Service
public class JwtService {

    private static final int MIN_SECRET_BYTES = 32;

    private final JwtProperties properties;
    private SecretKey signingKey;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void init() {
        String secret = properties.secret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT_SECRET is required and must not be blank. Set JWT_SECRET in your environment."
            );
        }
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "JWT_SECRET must be at least 32 bytes (256 bits) for HS256 signing."
            );
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateAccessToken(User user, UUID activeBusinessId, Role activeRole) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(properties.accessTokenExpirationMs());

        JwtBuilder builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("fullName", user.getFullName())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey);

        if (activeBusinessId != null && activeRole != null) {
            builder.claim("businessId", activeBusinessId.toString());
            builder.claim("role", activeRole.name());
        }

        return builder.compact();
    }

    public ParsedJwt parseAndVerify(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        UUID userId = UUID.fromString(claims.getSubject());
        String email = claims.get("email", String.class);
        String fullName = claims.get("fullName", String.class);
        String businessIdRaw = claims.get("businessId", String.class);
        String roleRaw = claims.get("role", String.class);

        UUID businessId = businessIdRaw != null ? UUID.fromString(businessIdRaw) : null;
        Role role = roleRaw != null ? Role.valueOf(roleRaw) : null;

        return new ParsedJwt(userId, email, fullName, businessId, role);
    }

    public long getAccessTokenExpirationSeconds() {
        return Math.max(1L, properties.accessTokenExpirationMs() / 1000L);
    }

    public record ParsedJwt(
            UUID userId,
            String email,
            String fullName,
            UUID activeBusinessId,
            Role activeRole
    ) {
    }
}
