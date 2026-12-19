package com.smartbiz.core.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "smartbiz.security.rate-limit.enabled=true",
                "smartbiz.security.rate-limit.login-ip-max-attempts=5",
                "smartbiz.security.rate-limit.login-ip-window-seconds=60",
                "smartbiz.security.rate-limit.login-account-max-attempts=3",
                "smartbiz.security.rate-limit.login-account-window-seconds=60",
                "smartbiz.security.rate-limit.register-ip-max-attempts=10",
                "smartbiz.security.rate-limit.register-ip-window-seconds=60",
                "smartbiz.security.trusted-proxy-cidrs=127.0.0.1/32,::1/128"
        }
)
@ActiveProfiles("test")
class TrustedProxyRateLimitIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String uniqueEmail(String prefix) {
        return prefix + "+" + UUID.randomUUID() + "@smartbiz.test";
    }

    private ResponseEntity<String> postJson(String path, String body, String forwardedFor) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Forwarded-For", forwardedFor);
        return restTemplate.postForEntity(path, new HttpEntity<>(body, headers), String.class);
    }

    private ResponseEntity<String> register(String email, String forwardedFor) {
        return postJson("/api/v1/auth/register", """
                {"fullName": "Trusted Proxy User", "email": "%s", "password": "Password123!"}
                """.formatted(email), forwardedFor);
    }

    private ResponseEntity<String> login(String email, String password, String forwardedFor) {
        return postJson("/api/v1/auth/login", """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password), forwardedFor);
    }

    @Test
    void trustedProxyForwardedForSeparatesClientBuckets() {
        String emailA = uniqueEmail("trusted.proxy.a");
        String emailB = uniqueEmail("trusted.proxy.b");
        assertThat(register(emailA, "203.0.113.10").getStatusCode().value()).isEqualTo(201);
        assertThat(register(emailB, "203.0.113.20").getStatusCode().value()).isEqualTo(201);

        for (int i = 0; i < 3; i++) {
            assertThat(login(emailA, "WrongPassword123!", "203.0.113.10").getStatusCode().value())
                    .isEqualTo(401);
        }
        assertThat(login(emailA, "Password123!", "203.0.113.10").getStatusCode().value())
                .isEqualTo(429);

        // Another forwarded client IP is not blocked by the first client's bucket.
        assertThat(login(emailB, "Password123!", "203.0.113.20").getStatusCode().value())
                .isEqualTo(200);
    }
}
