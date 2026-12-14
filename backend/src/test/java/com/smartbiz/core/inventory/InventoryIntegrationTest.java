package com.smartbiz.core.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbiz.core.domain.model.Product;
import com.smartbiz.core.domain.repository.InventoryTransactionRepository;
import com.smartbiz.core.domain.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InventoryIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ProductRepository productRepository;
    @Autowired private InventoryTransactionRepository transactionRepository;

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

    private String createProduct(String token, String name, String sku, int stock, int threshold) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "sku": "%s",
                                  "costPrice": 5.00,
                                  "sellingPrice": 12.50,
                                  "stockQuantity": %d,
                                  "lowStockThreshold": %d
                                }
                                """.formatted(name, sku, stock, threshold)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void stockInOutAdjustmentNegativePreventionHistoryAndOverview() throws Exception {
        UserSession owner = registerUser("Inv Owner", "Inv Store A");
        String p1 = createProduct(owner.token(), "Paper Ream", "PAP-001", 10, 5);
        String p2 = createProduct(owner.token(), "Ink Cartridge", "INK-001", 2, 5);

        // 1. Stock In (+15 -> 25)
        mockMvc.perform(post("/api/v1/inventory/stock-in")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "quantity": 15, "reason": "Supplier delivery #104"}
                                """.formatted(p1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transactionType").value("STOCK_IN"))
                .andExpect(jsonPath("$.previousQuantity").value(10))
                .andExpect(jsonPath("$.quantityDelta").value(15))
                .andExpect(jsonPath("$.newQuantity").value(25))
                .andExpect(jsonPath("$.reason").value("Supplier delivery #104"));

        // 2. Stock Out (-6 -> 19)
        mockMvc.perform(post("/api/v1/inventory/stock-out")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "quantity": 6, "reason": "Internal store consumption"}
                                """.formatted(p1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transactionType").value("STOCK_OUT"))
                .andExpect(jsonPath("$.previousQuantity").value(25))
                .andExpect(jsonPath("$.quantityDelta").value(-6))
                .andExpect(jsonPath("$.newQuantity").value(19));

        // 3. Negative stock prevention (requesting 25 when 19 available -> 409)
        mockMvc.perform(post("/api/v1/inventory/stock-out")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "quantity": 25, "reason": "Oversell attempt"}
                                """.formatted(p1)))
                .andExpect(status().isConflict());

        // 4. Invalid quantities and missing reason -> 400
        mockMvc.perform(post("/api/v1/inventory/stock-in")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "quantity": 0, "reason": "Zero qty"}
                                """.formatted(p1)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/inventory/stock-out")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "quantity": 1, "reason": "   "}
                                """.formatted(p1)))
                .andExpect(status().isBadRequest());

        // 5. Stock Adjustment (19 -> 17, delta -2) and reject negative / no-op
        mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "newQuantity": 17, "reason": "Damaged units during count"}
                                """.formatted(p1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.transactionType").value("ADJUSTMENT"))
                .andExpect(jsonPath("$.previousQuantity").value(19))
                .andExpect(jsonPath("$.quantityDelta").value(-2))
                .andExpect(jsonPath("$.newQuantity").value(17));

        mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "newQuantity": -1, "reason": "Negative"}
                                """.formatted(p1)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "newQuantity": 17, "reason": "No change"}
                                """.formatted(p1)))
                .andExpect(status().isBadRequest());

        // 6. Inventory overview + lowStockOnly filter
        // p1: 17 units (selling 12.50, cost 5.00), p2: 2 units (lowStock!)
        // totalUnitsOnHand = 19, totalSellingValue = 237.50, totalCostValue = 95.00
        mockMvc.perform(get("/api/v1/inventory")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalActiveProducts").value(2))
                .andExpect(jsonPath("$.lowStockCount").value(1))
                .andExpect(jsonPath("$.outOfStockCount").value(0))
                .andExpect(jsonPath("$.totalUnitsOnHand").value(19))
                .andExpect(jsonPath("$.totalSellingValue").value(237.5))
                .andExpect(jsonPath("$.totalCostValue").value(95.0))
                .andExpect(jsonPath("$.products.totalElements").value(2));

        mockMvc.perform(get("/api/v1/inventory")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("lowStockOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products.totalElements").value(1))
                .andExpect(jsonPath("$.products.content[0].id").value(p2));

        // 7. Transaction history filtering by product, type, and date
        String todayUtc = LocalDate.now(ZoneOffset.UTC).toString();
        mockMvc.perform(get("/api/v1/inventory/transactions")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("productId", p1)
                        .param("from", todayUtc)
                        .param("to", todayUtc))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4)); // initial + stock-in + stock-out + adjustment

        mockMvc.perform(get("/api/v1/inventory/transactions")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("productId", p1)
                        .param("type", "ADJUSTMENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].newQuantity").value(17));

        // 8. Inactive product stock update rejected -> 409
        mockMvc.perform(delete("/api/v1/products/" + p2)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/inventory/stock-in")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "quantity": 5, "reason": "Inactive product"}
                                """.formatted(p2)))
                .andExpect(status().isConflict());
    }

    @Test
    void enforcesRoleAuthorizationAndCrossBusinessIsolation() throws Exception {
        UserSession ownerA = registerUser("Inv Owner A", "Alpha Inv");
        UserSession ownerB = registerUser("Inv Owner B", "Beta Inv");
        UserSession staffA = registerUser("Inv Staff A", null);
        UserSession adminA = registerUser("Inv Admin A", null);

        mockMvc.perform(post("/api/v1/businesses/" + ownerA.businessId() + "/members")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(staffA.email())))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/businesses/" + ownerA.businessId() + "/members")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "ADMIN"}
                                """.formatted(adminA.email())))
                .andExpect(status().isCreated());

        String staffToken = loginToken(staffA.email());
        String adminToken = loginToken(adminA.email());

        String alphaProductId = createProduct(ownerA.token(), "Alpha Item", "ALP-100", 10, 2);

        // STAFF can read overview/transactions and perform operational stock-in / stock-out
        mockMvc.perform(get("/api/v1/inventory").header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/inventory/stock-in")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "quantity": 4, "reason": "Staff restock"}
                                """.formatted(alphaProductId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.newQuantity").value(14));

        mockMvc.perform(post("/api/v1/inventory/stock-out")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "quantity": 2, "reason": "Staff dispatch"}
                                """.formatted(alphaProductId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.newQuantity").value(12));

        // STAFF CANNOT perform administrative stock adjustment -> 403 Forbidden
        mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "newQuantity": 50, "reason": "Unauthorized adjustment"}
                                """.formatted(alphaProductId)))
                .andExpect(status().isForbidden());

        // ADMIN CAN perform stock adjustment -> 201
        mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "newQuantity": 15, "reason": "Admin audit adjustment"}
                                """.formatted(alphaProductId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.newQuantity").value(15));

        // Cross-business isolation: Beta gets empty overview/history and 404 on Alpha's product
        mockMvc.perform(get("/api/v1/inventory").header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalActiveProducts").value(0));

        mockMvc.perform(get("/api/v1/inventory/transactions").header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(post("/api/v1/inventory/stock-in")
                        .header("Authorization", "Bearer " + ownerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "quantity": 5, "reason": "Cross tenant"}
                                """.formatted(alphaProductId)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/inventory/stock-out")
                        .header("Authorization", "Bearer " + ownerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "quantity": 1, "reason": "Cross tenant"}
                                """.formatted(alphaProductId)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .header("Authorization", "Bearer " + ownerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId": "%s", "newQuantity": 0, "reason": "Cross tenant"}
                                """.formatted(alphaProductId)))
                .andExpect(status().isNotFound());
    }

    @Test
    void concurrentStockUpdatesRemainExactWithPessimisticLocking() throws Exception {
        UserSession owner = registerUser("Conc Owner", "Concurrency Store");
        String productId = createProduct(owner.token(), "Concurrent Item", "CNC-001", 50, 5);

        int threadCount = 8;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        // 4 threads add +5 (+20 total), 4 threads remove -3 (-12 total) -> expected final stock: 50 + 20 - 12 = 58
        for (int i = 0; i < threadCount; i++) {
            final boolean isStockIn = (i % 2 == 0);
            final int idx = i;
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                String endpoint = isStockIn ? "/api/v1/inventory/stock-in" : "/api/v1/inventory/stock-out";
                int qty = isStockIn ? 5 : 3;
                MvcResult res = mockMvc.perform(post(endpoint)
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"productId": "%s", "quantity": %d, "reason": "Concurrent op %d"}
                                        """.formatted(productId, qty, idx)))
                        .andReturn();
                return res.getResponse().getStatus();
            }));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        for (Future<Integer> future : futures) {
            assertThat(future.get(15, TimeUnit.SECONDS)).isEqualTo(201);
        }
        executor.shutdown();

        Product updated = productRepository.findByIdAndBusinessId(
                UUID.fromString(productId), UUID.fromString(owner.businessId())
        ).orElseThrow();
        assertThat(updated.getStockQuantity()).isEqualTo(58);

        var txs = transactionRepository.findAllByBusinessIdAndProductIdOrderByCreatedAtDesc(
                UUID.fromString(owner.businessId()), UUID.fromString(productId)
        );
        // 1 initial + 8 concurrent operations = 9 transactions
        assertThat(txs).hasSize(9);
    }
}
