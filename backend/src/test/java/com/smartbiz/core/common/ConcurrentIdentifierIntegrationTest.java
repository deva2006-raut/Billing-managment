package com.smartbiz.core.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ConcurrentIdentifierIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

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
        JsonNode bizNode = json.get("user").get("activeBusinessId");
        String businessId = (bizNode != null && !bizNode.isNull()) ? bizNode.asText() : null;
        return new UserSession(email, json.get("accessToken").asText(), businessId);
    }

    @FunctionalInterface
    private interface IndexedRequest {
        MvcResult execute(int index) throws Exception;
    }

    private List<MvcResult> runConcurrently(int threads, IndexedRequest request) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcResult>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                final int index = i;
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    return request.execute(index);
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<MvcResult> results = new ArrayList<>();
            for (Future<MvcResult> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private int httpStatus(MvcResult result) {
        return result.getResponse().getStatus();
    }

    @Test
    void concurrentCustomerCreationGeneratesUniqueCodes() throws Exception {
        UserSession owner = registerUser("Conc Customer Owner", "Conc Customer Store");

        List<MvcResult> results = runConcurrently(8, i ->
                mockMvc.perform(post("/api/v1/customers")
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"name": "Concurrent Customer %d"}
                                        """.formatted(i)))
                        .andReturn());

        assertThat(results).allMatch(result -> httpStatus(result) == 201);
        Set<String> codes = new HashSet<>();
        for (MvcResult result : results) {
            JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
            codes.add(json.get("customerCode").asText());
        }
        assertThat(codes).hasSize(8);
        assertThat(codes).allMatch(code -> code.startsWith("CUST-"));

        mockMvc.perform(get("/api/v1/customers")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(8));
    }

    @Test
    void concurrentDuplicateProductSkuCreatesOnlyOneProductAndReturnsConflicts() throws Exception {
        UserSession owner = registerUser("Conc Product Owner", "Conc Product Store");

        List<MvcResult> results = runConcurrently(4, i ->
                mockMvc.perform(post("/api/v1/products")
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"name": "Race Product %d", "sku": "RACE-SKU-001", "sellingPrice": 100.00}
                                        """.formatted(i)))
                        .andReturn());

        assertThat(results.stream().filter(result -> httpStatus(result) == 201).count()).isEqualTo(1);
        assertThat(results.stream().filter(result -> httpStatus(result) == 409).count()).isEqualTo(3);

        mockMvc.perform(get("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("search", "RACE-SKU-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void concurrentDuplicateCategoryNameCreatesOnlyOneCategoryAndReturnsConflicts() throws Exception {
        UserSession owner = registerUser("Conc Category Owner", "Conc Category Store");

        List<MvcResult> results = runConcurrently(4, i ->
                mockMvc.perform(post("/api/v1/categories")
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"name": "Race Category"}
                                        """))
                        .andReturn());

        assertThat(results.stream().filter(result -> httpStatus(result) == 201).count()).isEqualTo(1);
        assertThat(results.stream().filter(result -> httpStatus(result) == 409).count()).isEqualTo(3);

        mockMvc.perform(get("/api/v1/categories")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("search", "Race Category"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void concurrentDuplicateRegistrationCreatesOnlyOneAccountAndReturnsConflicts() throws Exception {
        String email = "race.register+" + UUID.randomUUID() + "@smartbiz.test";

        List<MvcResult> results = runConcurrently(4, i ->
                mockMvc.perform(post("/api/v1/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"fullName": "Race Register %d", "email": "%s", "password": "Password123!"}
                                        """.formatted(i, email)))
                        .andReturn());

        assertThat(results.stream().filter(result -> httpStatus(result) == 201).count()).isEqualTo(1);
        assertThat(results.stream().filter(result -> httpStatus(result) == 409).count()).isEqualTo(3);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "Password123!"}
                                """.formatted(email)))
                .andExpect(status().isOk());
    }
}
