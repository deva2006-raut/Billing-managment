package com.smartbiz.core.auth;

import com.smartbiz.core.common.UnauthorizedException;
import com.smartbiz.core.domain.model.RefreshToken;
import com.smartbiz.core.domain.model.User;
import com.smartbiz.core.domain.repository.RefreshTokenRepository;
import com.smartbiz.core.security.JwtProperties;
import com.smartbiz.core.security.TokenHashUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Manages opaque refresh tokens with SHA-256 hashing, single-use rotation,
 * and automatic token-family revocation upon reuse detection.
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    public static final String SESSION_HINT_COOKIE_NAME = "smartbiz_session_hint";

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtProperties jwtProperties;

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository, JwtProperties jwtProperties) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public IssuedRefreshToken issueNewFamilyToken(User user, UUID activeBusinessId) {
        return createToken(user, activeBusinessId, UUID.randomUUID());
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public RotatedRefreshToken rotateToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new UnauthorizedException("Refresh token is missing.");
        }

        String tokenHash = TokenHashUtil.sha256Hex(rawToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token."));

        Instant now = Instant.now();

        if (existing.isRevoked()) {
            // Reuse detection: a previously rotated/revoked token was replayed!
            existing.setReuseDetectedAt(now);
            refreshTokenRepository.save(existing);
            int revokedCount = refreshTokenRepository.revokeActiveByFamilyId(existing.getFamilyId(), now);
            log.warn(
                    "SECURITY ALERT: Refresh token reuse detected for userId={} familyId={}; revoked {} active token(s).",
                    existing.getUser().getId(),
                    existing.getFamilyId(),
                    revokedCount
            );
            throw new UnauthorizedException("Refresh token reuse detected. Session has been revoked.");
        }

        if (existing.isExpired()) {
            existing.setRevokedAt(now);
            refreshTokenRepository.save(existing);
            throw new UnauthorizedException("Refresh token has expired.");
        }

        User user = existing.getUser();
        if (!user.isActive()) {
            refreshTokenRepository.revokeAllActiveByUserId(user.getId(), now);
            throw new UnauthorizedException("User account is inactive.");
        }

        IssuedRefreshToken next = createToken(user, existing.getActiveBusinessId(), existing.getFamilyId());
        existing.setRevokedAt(now);
        existing.setReplacedByTokenHash(next.tokenHash());
        refreshTokenRepository.save(existing);

        return new RotatedRefreshToken(user, existing.getActiveBusinessId(), next.rawToken());
    }

    @Transactional
    public void updateActiveBusinessForCookie(String rawToken, UUID userId, UUID activeBusinessId) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String tokenHash = TokenHashUtil.sha256Hex(rawToken);
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            if (!token.isRevoked() && !token.isExpired() && token.getUser().getId().equals(userId)) {
                token.setActiveBusinessId(activeBusinessId);
                refreshTokenRepository.save(token);
            }
        });
    }

    @Transactional
    public void revokeByRawToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String tokenHash = TokenHashUtil.sha256Hex(rawToken);
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            refreshTokenRepository.revokeActiveByFamilyId(token.getFamilyId(), Instant.now());
        });
    }

    public ResponseCookie buildRefreshCookie(String rawToken) {
        return ResponseCookie.from(jwtProperties.refreshCookieName(), rawToken)
                .httpOnly(true)
                .secure(jwtProperties.refreshCookieSecure())
                .sameSite("Strict")
                .path("/api/v1/auth")
                .maxAge(Duration.ofMillis(jwtProperties.refreshTokenExpirationMs()))
                .build();
    }

    public ResponseCookie clearRefreshCookie() {
        return ResponseCookie.from(jwtProperties.refreshCookieName(), "")
                .httpOnly(true)
                .secure(jwtProperties.refreshCookieSecure())
                .sameSite("Strict")
                .path("/api/v1/auth")
                .maxAge(0)
                .build();
    }

    /** Non-secret, JS-readable marker so unauthenticated clients skip /auth/refresh. */
    public ResponseCookie buildSessionHintCookie() {
        return ResponseCookie.from(SESSION_HINT_COOKIE_NAME, "1")
                .httpOnly(false)
                .secure(jwtProperties.refreshCookieSecure())
                .sameSite("Strict")
                .path("/")
                .maxAge(Duration.ofMillis(jwtProperties.refreshTokenExpirationMs()))
                .build();
    }

    public ResponseCookie clearSessionHintCookie() {
        return ResponseCookie.from(SESSION_HINT_COOKIE_NAME, "")
                .httpOnly(false)
                .secure(jwtProperties.refreshCookieSecure())
                .sameSite("Strict")
                .path("/")
                .maxAge(0)
                .build();
    }

    public String getCookieName() {
        return jwtProperties.refreshCookieName();
    }

    private IssuedRefreshToken createToken(User user, UUID activeBusinessId, UUID familyId) {
        String rawToken = TokenHashUtil.generateOpaqueToken();
        String tokenHash = TokenHashUtil.sha256Hex(rawToken);

        RefreshToken entity = new RefreshToken();
        entity.setUser(user);
        entity.setActiveBusinessId(activeBusinessId);
        entity.setFamilyId(familyId);
        entity.setTokenHash(tokenHash);
        entity.setExpiresAt(Instant.now().plusMillis(jwtProperties.refreshTokenExpirationMs()));
        refreshTokenRepository.save(entity);

        return new IssuedRefreshToken(rawToken, tokenHash, entity.getFamilyId());
    }

    public record IssuedRefreshToken(String rawToken, String tokenHash, UUID familyId) {
    }

    public record RotatedRefreshToken(User user, UUID activeBusinessId, String newRawToken) {
    }
}
