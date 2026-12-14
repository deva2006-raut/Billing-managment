package com.smartbiz.core.category;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbiz.core.domain.model.Product;
import com.smartbiz.core.domain.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CategoryIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ProductRepository productRepository;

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
    void categoryCrudPaginationSearchDuplicateAndDeactivationLifecycle() throws Exception {
        UserSession owner = registerUser("Cat Owner", "Cat Store A");

        // 1. Create categories
        MvcResult createRes = mockMvc.perform(post("/api/v1/categories")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Electronics", "description": "Gadgets and devices"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.name").value("Electronics"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();

        String electronicsId = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/categories")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Beverages", "description": "Cold drinks"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/categories")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Apparel", "description": "Clothing"}
                                """))
                .andExpect(status().isCreated());

        // 2. Duplicate category name rejected (case-insensitive)
        mockMvc.perform(post("/api/v1/categories")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "electronics", "description": "Duplicate"}
                                """))
                .andExpect(status().isConflict());

        // 3. List categories with pagination (sorted ASC: Apparel, Beverages, Electronics)
        mockMvc.perform(get("/api/v1/categories")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].name").value("Apparel"))
                .andExpect(jsonPath("$.content[1].name").value("Beverages"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        // Search filter
        mockMvc.perform(get("/api/v1/categories")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("search", "gadget"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Electronics"));

        // 4. Retrieve single category
        mockMvc.perform(get("/api/v1/categories/" + electronicsId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Electronics"));

        // 5. Update category (and reject duplicate name on update)
        mockMvc.perform(put("/api/v1/categories/" + electronicsId)
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Consumer Electronics", "description": "Updated gadgets"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Consumer Electronics"))
                .andExpect(jsonPath("$.description").value("Updated gadgets"));

        mockMvc.perform(put("/api/v1/categories/" + electronicsId)
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Beverages"}
                                """))
                .andExpect(status().isConflict());

        // 6. Prevent deactivation when active product depends on category
        Product linkedProduct = new Product();
        linkedProduct.setBusinessId(UUID.fromString(owner.businessId()));
        linkedProduct.setCategoryId(UUID.fromString(electronicsId));
        linkedProduct.setSku("SKU-ELEC-" + UUID.randomUUID().toString().substring(0, 6));
        linkedProduct.setName("USB Charger");
        linkedProduct.setUnitPrice(new BigDecimal("19.99"));
        linkedProduct.setStockQuantity(5);
        linkedProduct.setActive(true);
        linkedProduct = productRepository.save(linkedProduct);

        mockMvc.perform(delete("/api/v1/categories/" + electronicsId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/v1/categories/" + electronicsId)
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Consumer Electronics", "active": false}
                                """))
                .andExpect(status().isConflict());

        // 7. Deactivate product, then category deactivation succeeds
        linkedProduct.setActive(false);
        productRepository.save(linkedProduct);

        mockMvc.perform(delete("/api/v1/categories/" + electronicsId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        // Active filter confirms deactivated category excluded when active=true
        mockMvc.perform(get("/api/v1/categories")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void enforcesAuthRoleAuthorizationAndCrossBusinessIsolation() throws Exception {
        UserSession ownerA = registerUser("Owner One", "Business Alpha");
        UserSession ownerB = registerUser("Owner Two", "Business Beta");
        UserSession staffA = registerUser("Staff One", null);
        UserSession adminA = registerUser("Admin One", null);
        UserSession noBizUser = registerUser("No Biz", null);

        // Add staffA and adminA to Business Alpha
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

        // Unauthenticated requests -> 401
        mockMvc.perform(get("/api/v1/categories")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Blocked"}
                                """))
                .andExpect(status().isUnauthorized());

        // User without active business -> 403
        mockMvc.perform(get("/api/v1/categories")
                        .header("Authorization", "Bearer " + noBizUser.token()))
                .andExpect(status().isForbidden());

        // ADMIN can create category
        MvcResult adminCatRes = mockMvc.perform(post("/api/v1/categories")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Hardware"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String alphaCatId = objectMapper.readTree(adminCatRes.getResponse().getContentAsString()).get("id").asText();

        // STAFF can read list and single category, but CANNOT create, update, or deactivate (403)
        mockMvc.perform(get("/api/v1/categories")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/v1/categories/" + alphaCatId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/categories")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Unauthorized"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/categories/" + alphaCatId)
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Tampered"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/categories/" + alphaCatId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());

        // Cross-business isolation: Business Beta can create same name "Hardware",
        // never sees Alpha's categories, and gets 404 on Alpha's category ID
        mockMvc.perform(post("/api/v1/categories")
                        .header("Authorization", "Bearer " + ownerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Hardware"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/categories")
                        .header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get("/api/v1/categories/" + alphaCatId)
                        .header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/v1/categories/" + alphaCatId)
                        .header("Authorization", "Bearer " + ownerB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Cross Tenant Edit"}
                                """))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/categories/" + alphaCatId)
                        .header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isNotFound());
    }
}
