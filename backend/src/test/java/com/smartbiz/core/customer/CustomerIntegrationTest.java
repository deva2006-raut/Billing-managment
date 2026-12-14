package com.smartbiz.core.customer;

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

import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerIntegrationTest {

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
    void customerCrudValidationDuplicatesAndPurchaseHistory() throws Exception {
        UserSession ownerA = registerUser("Cust OwnerA", "Alpha Mart");

        // Invalid GSTIN and email rejected
        mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Bad Client", "email": "not-an-email", "gstin": "INVALIDGST"}
                                """))
                .andExpect(status().isBadRequest());

        // Create valid customer with GSTIN & stateCode
        MvcResult createdRes = mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Acme Corp",
                                  "email": "billing@acme.test",
                                  "phone": "+919876543210",
                                  "address": "123 MG Road, Pune",
                                  "gstin": "27AABCU9603R1ZM",
                                  "stateCode": "MH"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerCode").value("CUST-0001"))
                .andExpect(jsonPath("$.gstin").value("27AABCU9603R1ZM"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();

        String customerId = objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asText();

        // Duplicate email within same business -> 409 Conflict
        mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Dup Email", "email": "BILLING@ACME.TEST", "phone": "+919800000001"}
                                """))
                .andExpect(status().isConflict());

        // Search & Pagination
        mockMvc.perform(get("/api/v1/customers")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .param("search", "Acme"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].name").value("Acme Corp"));

        // Update customer
        mockMvc.perform(put("/api/v1/customers/" + customerId)
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Acme Enterprises",
                                  "email": "billing@acme.test",
                                  "phone": "+919876543210",
                                  "address": "456 Park Ave",
                                  "gstin": "27AABCU9603R1ZM",
                                  "stateCode": "MH",
                                  "customerCode": "CUST-0001",
                                  "active": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Acme Enterprises"));

        // Purchase history initially empty
        mockMvc.perform(get("/api/v1/customers/" + customerId + "/invoices")
                        .header("Authorization", "Bearer " + ownerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));

        // Deactivate customer
        mockMvc.perform(delete("/api/v1/customers/" + customerId)
                        .header("Authorization", "Bearer " + ownerA.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void customerTenantIsolationAndStaffRoleAuthorization() throws Exception {
        UserSession ownerA = registerUser("Cust Owner", "Biz Alpha");
        UserSession staffA = registerUser("Cust Staff", null);
        UserSession ownerB = registerUser("Cust OwnerB", "Biz Beta");

        mockMvc.perform(post("/api/v1/businesses/" + ownerA.businessId() + "/members")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(staffA.email())))
                .andExpect(status().isCreated());
        String staffToken = loginToken(staffA.email());

        // STAFF can create customer at POS
        MvcResult staffCreated = mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Walk-in Regular", "phone": "+15551234567"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        String custId = objectMapper.readTree(staffCreated.getResponse().getContentAsString()).get("id").asText();

        // STAFF cannot deactivate customer -> 403 Forbidden (via DELETE or PUT active flag bypass)
        mockMvc.perform(delete("/api/v1/customers/" + custId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/customers/" + custId)
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Walk-in Regular", "active": false}
                                """))
                .andExpect(status().isForbidden());

        // Business B cannot read, update, deactivate, or view purchase history of Business A's customer -> 404
        mockMvc.perform(get("/api/v1/customers/" + custId)
                        .header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/customers/" + custId + "/invoices")
                        .header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/customers/" + custId)
                        .header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isNotFound());
    }
}
