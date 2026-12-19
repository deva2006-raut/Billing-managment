package com.smartbiz.core.analytics.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AiServiceProperties aiServiceProperties;

    private record UserSession(String email, String token, String businessId) {}

    private UserSession registerUser(String name, String businessName) throws Exception {
        String email = name.toLowerCase().replace(" ", ".") + "+" + UUID.randomUUID() + "@smartbiz.test";
        String body = businessName == null
                ? """
                  {"fullName": "%s", "email": "%s", "password": "Password123!"}
                  """.formatted(name, email)
                : """
                  {"fullName": "%s", "email": "%s", "password": "Password123!", "businessName": "%s"}
                  """.formatted(name, email, businessName);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        String token = json.get("accessToken").asText();
        JsonNode bizNode = json.get("user").get("activeBusinessId");
        String businessId = (bizNode != null && !bizNode.isNull()) ? bizNode.asText() : null;
        return new UserSession(email, token, businessId);
    }

    private String loginToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "Password123!"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void aiClientSendsInternalKeyStripsCustomerPiiAndRespectsRbacAndIsolation() throws Exception {
        UserSession ownerA = registerUser("AI OwnerA", "AI Alpha Store");
        UserSession staffA = registerUser("AI StaffA", null);
        UserSession ownerB = registerUser("AI OwnerB", "AI Beta Store");

        mockMvc.perform(post("/api/v1/businesses/" + ownerA.businessId() + "/members")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(staffA.email())))
                .andExpect(status().isCreated());
        String staffToken = loginToken(staffA.email());

        // Create a customer with sensitive PII and a product + sale in Business A
        MvcResult custRes = mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Confidential Buyer Name",
                                  "email": "private.pii@secretbuyer.test",
                                  "phone": "+919988776655",
                                  "gstin": "27AABCU9603R1ZM"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String customerId = objectMapper.readTree(custRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult prodRes = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "AI SKU Item", "sku": "AI-1", "sellingPrice": 150.00, "stockQuantity": 12}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String productId = objectMapper.readTree(prodRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerId": "%s", "items": [{"productId": "%s", "quantity": 2}]}
                                """.formatted(customerId, productId)))
                .andExpect(status().isCreated());

        // STAFF cannot access AI analytics endpoints -> 403 Forbidden
        mockMvc.perform(get("/api/v1/analytics/ai/forecast")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/analytics/ai/insights")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());

        // Start embedded mock AI HTTP server to verify wire auth, payload anonymization, and response parsing
        String originalUrl = aiServiceProperties.getUrl();
        AtomicReference<String> receivedHeader = new AtomicReference<>();
        AtomicReference<String> receivedForecastBody = new AtomicReference<>();
        AtomicReference<String> receivedInsightsBody = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/v1/ai/forecast", exchange -> {
            receivedHeader.set(exchange.getRequestHeaders().getFirst("X-Internal-Service-Key"));
            String reqBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            receivedForecastBody.set(reqBody);
            JsonNode reqJson = objectMapper.readTree(reqBody);
            String bizRef = reqJson.get("business_ref").asText();
            String resp = """
                    {
                      "status": "INSUFFICIENT_DATA",
                      "business_ref": "%s",
                      "currency_code": "USD",
                      "forecast_period": "Unavailable",
                      "data_period_used": "2026-12-13 to 2026-12-13",
                      "data_points_count": 1,
                      "methodology": "Blended OLS + WMA",
                      "confidence_level": "N/A",
                      "trend_direction": "INSUFFICIENT_DATA",
                      "predicted_total_revenue": null,
                      "predictions": [],
                      "product_predictions": [],
                      "insufficient_data_reason": "At least 7 daily historical data points are required.",
                      "limitations": ["Demo limitation"]
                    }
                    """.formatted(bizRef);
            byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.createContext("/internal/v1/ai/insights", exchange -> {
            receivedHeader.set(exchange.getRequestHeaders().getFirst("X-Internal-Service-Key"));
            String reqBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            receivedInsightsBody.set(reqBody);
            String resp = """
                    {
                      "status": "READY",
                      "business_ref": "anon",
                      "currency_code": "USD",
                      "data_period_used": "2026-12-13 to 2026-12-13",
                      "data_points_count": 1,
                      "sales_trend_direction": "INSUFFICIENT_DATA",
                      "sales_trend_percent": null,
                      "anomaly_detection_ready": false,
                      "anomaly_insufficient_reason": "Need 14 days",
                      "anomalies": [],
                      "low_stock_alerts": [],
                      "insights": [{"code": "DATA_CHECK", "category": "DATA_READINESS", "severity": "INFO", "title": "Need more history", "message": "Collect 7+ days"}],
                      "limitations": ["No PII"]
                    }
                    """;
            byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();

        try {
            aiServiceProperties.setUrl("http://127.0.0.1:" + server.getAddress().getPort());

            mockMvc.perform(get("/api/v1/analytics/ai/forecast")
                            .header("Authorization", "Bearer " + ownerA.token())
                            .param("horizonDays", "14"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aiServiceAvailable").value(true))
                    .andExpect(jsonPath("$.status").value("INSUFFICIENT_DATA"))
                    .andExpect(jsonPath("$.dataPointsCount").value(1));

            assertThat(receivedHeader.get()).isEqualTo(aiServiceProperties.getInternalKey());
            // Verify NO customer PII was sent to Python AI service and LocalDate uses ISO string (not [y,m,d])
            JsonNode forecastReqJson = objectMapper.readTree(receivedForecastBody.get());
            assertThat(forecastReqJson.get("daily_series").get(0).get("metric_date").isTextual()).isTrue();
            assertThat(receivedForecastBody.get()).contains(ownerA.businessId());
            assertThat(receivedForecastBody.get()).doesNotContain("Confidential Buyer Name");
            assertThat(receivedForecastBody.get()).doesNotContain("private.pii@secretbuyer.test");
            assertThat(receivedForecastBody.get()).doesNotContain("+919988776655");
            assertThat(receivedForecastBody.get()).doesNotContain("27AABCU9603R1ZM");

            mockMvc.perform(get("/api/v1/analytics/ai/insights")
                            .header("Authorization", "Bearer " + ownerA.token()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aiServiceAvailable").value(true))
                    .andExpect(jsonPath("$.status").value("READY"));

            // Business B never receives Business A's aggregated data
            mockMvc.perform(get("/api/v1/analytics/ai/insights")
                            .header("Authorization", "Bearer " + ownerB.token()))
                    .andExpect(status().isOk());
            assertThat(receivedInsightsBody.get()).contains(ownerB.businessId());
            assertThat(receivedInsightsBody.get()).doesNotContain("AI-1");
        } finally {
            server.stop(0);
            aiServiceProperties.setUrl(originalUrl);
        }
    }

    @Test
    void aiClientNormalizesConfiguredKeyAndDegradesSafelyOnMissingOrRejectedKey() throws Exception {
        UserSession owner = registerUser("AI Auth Check", "AI Auth Store");
        String originalUrl = aiServiceProperties.getUrl();
        String originalKey = aiServiceProperties.getInternalKey();
        String expectedKey = "backend-test-ai-key";
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<String> receivedHeader = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/v1/ai/forecast", exchange -> {
            calls.incrementAndGet();
            receivedHeader.set(exchange.getRequestHeaders().getFirst("X-Internal-Service-Key"));
            if (!expectedKey.equals(receivedHeader.get())) {
                exchange.sendResponseHeaders(401, -1);
                exchange.close();
                return;
            }
            String resp = """
                    {
                      "status": "INSUFFICIENT_DATA",
                      "business_ref": "biz-1",
                      "currency_code": "USD",
                      "forecast_period": "Unavailable",
                      "data_period_used": "2026-12-13 to 2026-12-13",
                      "data_points_count": 1,
                      "methodology": "Blended OLS + WMA",
                      "confidence_level": "N/A",
                      "trend_direction": "INSUFFICIENT_DATA",
                      "predicted_total_revenue": null,
                      "predictions": [],
                      "product_predictions": [],
                      "insufficient_data_reason": "At least 7 daily historical data points are required.",
                      "limitations": ["Demo limitation"]
                    }
                    """;
            byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();

        try {
            aiServiceProperties.setUrl("http://127.0.0.1:" + server.getAddress().getPort());

            // Surrounding whitespace in the configured key is normalized before sending.
            aiServiceProperties.setInternalKey("  " + expectedKey + " \n");
            mockMvc.perform(get("/api/v1/analytics/ai/forecast")
                            .header("Authorization", "Bearer " + owner.token()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aiServiceAvailable").value(true))
                    .andExpect(jsonPath("$.status").value("INSUFFICIENT_DATA"));
            assertThat(receivedHeader.get()).isEqualTo(expectedKey);
            assertThat(calls.get()).isEqualTo(1);

            // An AI 401 maps to a safe UNAVAILABLE response without leaking either key.
            aiServiceProperties.setInternalKey("wrong-backend-key");
            MvcResult rejected = mockMvc.perform(get("/api/v1/analytics/ai/forecast")
                            .header("Authorization", "Bearer " + owner.token()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aiServiceAvailable").value(false))
                    .andExpect(jsonPath("$.status").value("UNAVAILABLE"))
                    .andReturn();
            assertThat(rejected.getResponse().getContentAsString())
                    .doesNotContain("wrong-backend-key")
                    .doesNotContain(expectedKey);
            assertThat(calls.get()).isEqualTo(2);

            // Missing/blank configured key fails safe locally and makes no outbound call.
            aiServiceProperties.setInternalKey("   \n\t ");
            MvcResult missing = mockMvc.perform(get("/api/v1/analytics/ai/forecast")
                            .header("Authorization", "Bearer " + owner.token()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aiServiceAvailable").value(false))
                    .andExpect(jsonPath("$.status").value("UNAVAILABLE"))
                    .andReturn();
            assertThat(missing.getResponse().getContentAsString())
                    .contains("not configured")
                    .doesNotContain(expectedKey);
            assertThat(calls.get()).isEqualTo(2);
        } finally {
            server.stop(0);
            aiServiceProperties.setUrl(originalUrl);
            aiServiceProperties.setInternalKey(originalKey);
        }
    }

    @Test
    void aiClientDegradesSafelyOnForbiddenAndServiceUnavailableResponses() throws Exception {
        UserSession owner = registerUser("AI 403 503", "AI Hardening Store");
        String originalUrl = aiServiceProperties.getUrl();
        String originalKey = aiServiceProperties.getInternalKey();
        String expectedKey = "backend-403-503-key";
        AtomicInteger status = new AtomicInteger(403);
        AtomicInteger calls = new AtomicInteger();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        for (String path : List.of("/internal/v1/ai/forecast", "/internal/v1/ai/insights")) {
            server.createContext(path, exchange -> {
                calls.incrementAndGet();
                exchange.sendResponseHeaders(status.get(), -1);
                exchange.close();
            });
        }
        server.start();

        try {
            aiServiceProperties.setUrl("http://127.0.0.1:" + server.getAddress().getPort());
            aiServiceProperties.setInternalKey("  " + expectedKey + " \n");

            for (int code : List.of(403, 503)) {
                status.set(code);
                for (String endpoint : List.of("/api/v1/analytics/ai/forecast", "/api/v1/analytics/ai/insights")) {
                    MvcResult result = mockMvc.perform(get(endpoint)
                                    .header("Authorization", "Bearer " + owner.token()))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.aiServiceAvailable").value(false))
                            .andExpect(jsonPath("$.status").value("UNAVAILABLE"))
                            .andReturn();
                    assertThat(result.getResponse().getContentAsString())
                            .contains("status " + code)
                            .doesNotContain(expectedKey);
                }
            }
            assertThat(calls.get()).isEqualTo(4);
        } finally {
            server.stop(0);
            aiServiceProperties.setUrl(originalUrl);
            aiServiceProperties.setInternalKey(originalKey);
        }
    }

    @Test
    void aiClientGracefullyDegradesOnOfflineTimeoutAndAuthRejection() throws Exception {
        UserSession owner = registerUser("AI Fallback", "Fallback Store");
        String originalUrl = aiServiceProperties.getUrl();
        int originalReadTimeout = aiServiceProperties.getReadTimeoutMs();

        try {
            // 1. Offline / unreachable AI service returns clean UNAVAILABLE payload (HTTP 200, no secrets leaked)
            aiServiceProperties.setUrl("http://127.0.0.1:19999");
            MvcResult offlineRes = mockMvc.perform(get("/api/v1/analytics/ai/forecast")
                            .header("Authorization", "Bearer " + owner.token()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aiServiceAvailable").value(false))
                    .andExpect(jsonPath("$.status").value("UNAVAILABLE"))
                    .andReturn();
            assertThat(offlineRes.getResponse().getContentAsString())
                    .doesNotContain(aiServiceProperties.getInternalKey());

            // 2. Timeout handling (> readTimeoutMs)
            HttpServer slowServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            slowServer.createContext("/internal/v1/ai/insights", exchange -> {
                try {
                    Thread.sleep(600);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                exchange.sendResponseHeaders(200, 2);
                exchange.getResponseBody().write("{}".getBytes(StandardCharsets.UTF_8));
                exchange.close();
            });
            slowServer.start();
            try {
                aiServiceProperties.setUrl("http://127.0.0.1:" + slowServer.getAddress().getPort());
                aiServiceProperties.setReadTimeoutMs(200);
                mockMvc.perform(get("/api/v1/analytics/ai/insights")
                                .header("Authorization", "Bearer " + owner.token()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.aiServiceAvailable").value(false))
                        .andExpect(jsonPath("$.status").value("UNAVAILABLE"));
            } finally {
                slowServer.stop(0);
            }
        } finally {
            aiServiceProperties.setUrl(originalUrl);
            aiServiceProperties.setReadTimeoutMs(originalReadTimeout);
        }
    }
}
