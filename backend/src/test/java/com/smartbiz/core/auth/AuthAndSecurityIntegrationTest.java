package com.smartbiz.core.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbiz.core.domain.model.RefreshToken;
import com.smartbiz.core.domain.model.User;
import com.smartbiz.core.domain.repository.RefreshTokenRepository;
import com.smartbiz.core.domain.repository.UserRepository;
import com.smartbiz.core.security.TokenHashUtil;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndSecurityIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Test
    void registerHashesPasswordWithBcryptAndStoresOnlyHashedRefreshToken() throws Exception {
        String email = "alice+" + UUID.randomUUID() + "@smartbiz.test";
        String rawPassword = "StrongPassword123!";

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Alice Founder",
                                  "email": "%s",
                                  "password": "%s",
                                  "businessName": "Alice Retail"
                                }
                                """.formatted(email, rawPassword)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Set-Cookie"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.user.activeRole").value("OWNER"))
                .andReturn();

        User saved = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(saved.getPasswordHash()).isNotEqualTo(rawPassword);
        assertThat(saved.getPasswordHash()).startsWith("$2a$12$");

        Cookie refreshCookie = result.getResponse().getCookie("smartbiz_refresh_token");
        assertThat(refreshCookie).isNotNull();
        assertThat(refreshCookie.isHttpOnly()).isTrue();
        String rawRefreshToken = refreshCookie.getValue();

        // Raw token must never exist in DB; only SHA-256 hash exists
        assertThat(refreshTokenRepository.findByTokenHash(rawRefreshToken)).isEmpty();
        String expectedHash = TokenHashUtil.sha256Hex(rawRefreshToken);
        RefreshToken tokenEntity = refreshTokenRepository.findByTokenHash(expectedHash).orElseThrow();
        assertThat(tokenEntity.isRevoked()).isFalse();

        // Duplicate registration must fail with 409 Conflict
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Alice Duplicate",
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, rawPassword)))
                .andExpect(status().isConflict());
    }

    @Test
    void loginProfileRefreshRotationReuseDetectionAndLogoutLifecycle() throws Exception {
        String email = "bob+" + UUID.randomUUID() + "@smartbiz.test";
        String password = "SecurePassword99!";

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Bob Owner",
                                  "email": "%s",
                                  "password": "%s",
                                  "businessName": "Bob Logistics"
                                }
                                """.formatted(email, password)))
                .andExpect(status().isCreated());

        // Wrong password rejected with 401
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "WrongPassword!"
                                }
                                """.formatted(email)))
                .andExpect(status().isUnauthorized());

        // Valid login succeeds
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken = loginJson.get("accessToken").asText();
        Cookie cookie1 = loginResult.getResponse().getCookie("smartbiz_refresh_token");
        assertThat(cookie1).isNotNull();

        // /me requires valid JWT
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.activeRole").value("OWNER"));

        // Fetch CSRF token before cookie-backed refresh
        MvcResult csrfResult = mockMvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        Cookie xsrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();

        // Refresh without CSRF token must be rejected (403)
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(cookie1))
                .andExpect(status().isForbidden());

        // Valid refresh rotates T1 -> T2
        MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(cookie1, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();

        Cookie cookie2 = refreshResult.getResponse().getCookie("smartbiz_refresh_token");
        assertThat(cookie2).isNotNull();
        assertThat(cookie2.getValue()).isNotEqualTo(cookie1.getValue());

        // Replaying old token T1 triggers reuse detection and revokes the entire token family (including T2)
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(cookie1, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isUnauthorized());

        RefreshToken replayed = refreshTokenRepository.findByTokenHash(TokenHashUtil.sha256Hex(cookie1.getValue())).orElseThrow();
        assertThat(replayed.getReuseDetectedAt()).isNotNull();

        // T2 is now also revoked because family was invalidated
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(cookie2, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isUnauthorized());

        // New login + logout revokes session cleanly
        MvcResult secondLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cookie3 = secondLogin.getResponse().getCookie("smartbiz_refresh_token");
        assertThat(cookie3).isNotNull();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(cookie3, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(cookie3, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sessionHintCookieIsReadableNonSecretAndClearedOnLogoutAndFailedRefresh() throws Exception {
        String email = "hint+" + UUID.randomUUID() + "@smartbiz.test";
        String password = "SecurePassword99!";

        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Hint Owner",
                                  "email": "%s",
                                  "password": "%s",
                                  "businessName": "Hint Retail"
                                }
                                """.formatted(email, password)))
                .andExpect(status().isCreated())
                .andReturn();

        List<String> registerCookies = registerResult.getResponse().getHeaders("Set-Cookie");
        assertThat(registerCookies).anySatisfy(c -> {
            assertThat(c).contains("smartbiz_session_hint=1");
            assertThat(c).doesNotContainIgnoringCase("HttpOnly");
            assertThat(c).contains("SameSite=Strict");
            assertThat(c).contains("Path=/");
        });

        Cookie refreshCookie = registerResult.getResponse().getCookie("smartbiz_refresh_token");
        assertThat(refreshCookie).isNotNull();

        MvcResult csrfResult = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();

        MvcResult logoutResult = mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(refreshCookie, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(logoutResult.getResponse().getHeaders("Set-Cookie")).anySatisfy(c -> {
            assertThat(c).contains("smartbiz_session_hint=");
            assertThat(c).contains("Max-Age=0");
            assertThat(c).contains("Path=/");
        });

        // A failed/stale refresh also clears the hint so the next page load skips /auth/refresh.
        MvcResult failedRefresh = mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isUnauthorized())
                .andReturn();
        assertThat(failedRefresh.getResponse().getHeaders("Set-Cookie")).anySatisfy(c -> {
            assertThat(c).contains("smartbiz_session_hint=");
            assertThat(c).contains("Max-Age=0");
        });
    }
}
