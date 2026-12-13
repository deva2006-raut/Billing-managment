package com.smartbiz.core.product;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbiz.core.domain.model.InventoryTransactionType;
import com.smartbiz.core.domain.repository.InventoryTransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private InventoryTransactionRepository inventoryTransactionRepository;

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

    private String createCategory(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/categories")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "%s"}
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void productCrudSearchFilterSkuBarcodeUniquenessAndDeactivation() throws Exception {
        UserSession owner = registerUser("Prod Owner", "Prod Store A");
        String catDrinks = createCategory(owner.token(), "Drinks");
        String catSnacks = createCategory(owner.token(), "Snacks");

        // 1. Create product with initial stock -> verifies BigDecimal & initial stock transaction
        MvcResult createRes = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": "%s",
                                  "name": "Sparkling Water 500ml",
                                  "description": "Natural sparkling mineral water",
                                  "sku": "DRK-001",
                                  "barcode": "8901234567890",
                                  "costPrice": 0.45,
                                  "sellingPrice": 1.25,
                                  "stockQuantity": 3,
                                  "lowStockThreshold": 5,
                                  "unit": "btl"
                                }
                                """.formatted(catDrinks)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Sparkling Water 500ml"))
                .andExpect(jsonPath("$.categoryName").value("Drinks"))
                .andExpect(jsonPath("$.sku").value("DRK-001"))
                .andExpect(jsonPath("$.barcode").value("8901234567890"))
                .andExpect(jsonPath("$.costPrice").value(0.45))
                .andExpect(jsonPath("$.sellingPrice").value(1.25))
                .andExpect(jsonPath("$.stockQuantity").value(3))
                .andExpect(jsonPath("$.lowStock").value(true))
                .andExpect(jsonPath("$.unit").value("BTL"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();

        String product1Id = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("id").asText();

        var initialTxs = inventoryTransactionRepository.findAllByBusinessIdAndProductIdOrderByCreatedAtDesc(
                UUID.fromString(owner.businessId()), UUID.fromString(product1Id)
        );
        assertThat(initialTxs).hasSize(1);
        assertThat(initialTxs.get(0).getTransactionType()).isEqualTo(InventoryTransactionType.STOCK_IN);
        assertThat(initialTxs.get(0).getQuantityDelta()).isEqualTo(3);
        assertThat(initialTxs.get(0).getBalanceAfter()).isEqualTo(3);

        // 2. Create second product with null barcode and healthy stock
        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": "%s",
                                  "name": "Salted Chips",
                                  "sku": "SNK-001",
                                  "costPrice": 1.10,
                                  "sellingPrice": 2.50,
                                  "stockQuantity": 25,
                                  "lowStockThreshold": 5
                                }
                                """.formatted(catSnacks)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lowStock").value(false))
                .andExpect(jsonPath("$.unit").value("PCS"));

        // 3. Multiple null/blank barcodes allowed within same business
        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": "%s",
                                  "name": "Pretzels",
                                  "sku": "SNK-002",
                                  "barcode": "   ",
                                  "sellingPrice": 1.99
                                }
                                """.formatted(catSnacks)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.barcode").doesNotExist());

        // 4. Duplicate SKU rejected (case-insensitive) -> 409
        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Duplicate SKU",
                                  "sku": "drk-001",
                                  "sellingPrice": 5.00
                                }
                                """))
                .andExpect(status().isConflict());

        // 5. Duplicate barcode rejected -> 409
        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Duplicate Barcode",
                                  "sku": "DRK-999",
                                  "barcode": "8901234567890",
                                  "sellingPrice": 5.00
                                }
                                """))
                .andExpect(status().isConflict());

        // 6. Negative selling price / negative stock rejected -> 400
        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Bad Price",
                                  "sku": "BAD-001",
                                  "sellingPrice": -1.00,
                                  "stockQuantity": -5
                                }
                                """))
                .andExpect(status().isBadRequest());

        // 7. Pagination, search (name, SKU, barcode), category filter, lowStockOnly
        mockMvc.perform(get("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("page", "0")
                        .param("size", "2")
                        .param("sortBy", "sellingPrice")
                        .param("sortDir", "asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].sku").value("DRK-001"));

        mockMvc.perform(get("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("search", "8901234567890"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(product1Id));

        mockMvc.perform(get("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("lowStockOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));

        mockMvc.perform(get("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("categoryId", catSnacks))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // 8. Retrieve & update product (stockQuantity preserved)
        mockMvc.perform(get("/api/v1/products/" + product1Id)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("DRK-001"));

        mockMvc.perform(put("/api/v1/products/" + product1Id)
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": "%s",
                                  "name": "Sparkling Water 750ml",
                                  "description": "Large bottle",
                                  "sku": "DRK-001-L",
                                  "barcode": "8901234567890",
                                  "costPrice": 0.60,
                                  "sellingPrice": 1.80,
                                  "lowStockThreshold": 2,
                                  "unit": "BTL"
                                }
                                """.formatted(catDrinks)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Sparkling Water 750ml"))
                .andExpect(jsonPath("$.sku").value("DRK-001-L"))
                .andExpect(jsonPath("$.sellingPrice").value(1.80))
                .andExpect(jsonPath("$.stockQuantity").value(3))
                .andExpect(jsonPath("$.lowStock").value(false));

        // 9. Deactivate product -> active=false
        mockMvc.perform(delete("/api/v1/products/" + product1Id)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/v1/products")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void enforcesCategoryValidationRbacAndCrossBusinessIsolation() throws Exception {
        UserSession ownerA = registerUser("Prod Owner A", "Alpha Retail");
        UserSession ownerB = registerUser("Prod Owner B", "Beta Retail");
        UserSession staffA = registerUser("Prod Staff A", null);
        UserSession adminA = registerUser("Prod Admin A", null);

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

        String alphaCatId = createCategory(ownerA.token(), "Alpha Category");
        String betaCatId = createCategory(ownerB.token(), "Beta Category");
        String inactiveCatId = createCategory(ownerA.token(), "Inactive Category");
        mockMvc.perform(delete("/api/v1/categories/" + inactiveCatId)
                        .header("Authorization", "Bearer " + ownerA.token()))
                .andExpect(status().isOk());

        // Cross-business category assignment must be rejected (404 Not Found)
        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": "%s",
                                  "name": "Cross Biz Category Product",
                                  "sku": "CRS-001",
                                  "sellingPrice": 10.00
                                }
                                """.formatted(betaCatId)))
                .andExpect(status().isNotFound());

        // Inactive category assignment must be rejected (409 Conflict)
        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": "%s",
                                  "name": "Inactive Cat Product",
                                  "sku": "INA-001",
                                  "sellingPrice": 10.00
                                }
                                """.formatted(inactiveCatId)))
                .andExpect(status().isConflict());

        // ADMIN can create product
        MvcResult createdRes = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": "%s",
                                  "name": "Alpha Widget",
                                  "sku": "SHARED-SKU-1",
                                  "barcode": "SHARED-BAR-1",
                                  "sellingPrice": 25.00
                                }
                                """.formatted(alphaCatId)))
                .andExpect(status().isCreated())
                .andReturn();
        String alphaProductId = objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asText();

        // STAFF can read list & details, but CANNOT create/update/deactivate (403)
        mockMvc.perform(get("/api/v1/products").header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/v1/products/" + alphaProductId).header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Staff Forbidden", "sku": "STF-001", "sellingPrice": 5.00}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/products/" + alphaProductId)
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Tamper", "sku": "SHARED-SKU-1", "sellingPrice": 5.00}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/products/" + alphaProductId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());

        // Business B can reuse same SKU & barcode within its own tenant, and gets 404 on Alpha's product
        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + ownerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": "%s",
                                  "name": "Beta Widget",
                                  "sku": "SHARED-SKU-1",
                                  "barcode": "SHARED-BAR-1",
                                  "sellingPrice": 30.00
                                }
                                """.formatted(betaCatId)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/products/" + alphaProductId)
                        .header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/v1/products/" + alphaProductId)
                        .header("Authorization", "Bearer " + ownerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Cross Edit", "sku": "SHARED-SKU-1", "sellingPrice": 1.00}
                                """))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/products/" + alphaProductId)
                        .header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isNotFound());
    }
}
