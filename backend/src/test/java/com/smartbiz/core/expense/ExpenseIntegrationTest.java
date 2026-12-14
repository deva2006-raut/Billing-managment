package com.smartbiz.core.expense;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbiz.core.domain.model.ExpenseStatus;
import com.smartbiz.core.domain.repository.ExpenseRepository;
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
class ExpenseIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ExpenseRepository expenseRepository;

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
    void expenseCrudSoftCancellationAuditTrailAndImmutability() throws Exception {
        UserSession owner = registerUser("Exp Owner", "Exp Retail");

        // Invalid amount rejected
        mockMvc.perform(post("/api/v1/expenses")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category": "Rent", "title": "Invalid", "amount": 0.00, "incurredOn": "2026-12-01"}
                                """))
                .andExpect(status().isBadRequest());

        // Create active expense
        MvcResult createdRes = mockMvc.perform(post("/api/v1/expenses")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "category": "Rent",
                                  "title": "Store Lease December",
                                  "amount": 1200.00,
                                  "incurredOn": "2026-12-01",
                                  "notes": "Monthly shop rent"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.amount").value(1200.00))
                .andReturn();

        String expenseId = objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asText();

        // Update active expense
        mockMvc.perform(put("/api/v1/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "category": "Rent",
                                  "title": "Store Lease Dec (Adjusted)",
                                  "amount": 1250.00,
                                  "incurredOn": "2026-12-01",
                                  "notes": "Updated lease amount"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Store Lease Dec (Adjusted)"))
                .andExpect(jsonPath("$.amount").value(1250.00));

        // Filter by category and date range
        mockMvc.perform(get("/api/v1/expenses")
                        .header("Authorization", "Bearer " + owner.token())
                        .param("category", "rent")
                        .param("status", "ACTIVE")
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));

        // Cancel expense softly via POST /cancel — record remains in DB with audit metadata
        mockMvc.perform(post("/api/v1/expenses/" + expenseId + "/cancel")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Duplicate invoice entry"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("Duplicate invoice entry"))
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty());

        var persisted = expenseRepository.findById(UUID.fromString(expenseId)).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(ExpenseStatus.CANCELLED);

        // Cancelled expense cannot be edited or cancelled again -> 409 Conflict
        mockMvc.perform(put("/api/v1/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "category": "Rent",
                                  "title": "Attempt Edit",
                                  "amount": 900.00,
                                  "incurredOn": "2026-12-01"
                                }
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/v1/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isConflict());
    }

    @Test
    void expenseRbacStaffRestrictionsAndCrossBusinessIsolation() throws Exception {
        UserSession ownerA = registerUser("Exp OwnerA", "Alpha Biz");
        UserSession staffA = registerUser("Exp StaffA", null);
        UserSession ownerB = registerUser("Exp OwnerB", "Beta Biz");

        mockMvc.perform(post("/api/v1/businesses/" + ownerA.businessId() + "/members")
                        .header("Authorization", "Bearer " + ownerA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(staffA.email())))
                .andExpect(status().isCreated());
        String staffToken = loginToken(staffA.email());

        // STAFF can record an operational expense
        MvcResult staffCreated = mockMvc.perform(post("/api/v1/expenses")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "category": "Supplies",
                                  "title": "Thermal Printer Rolls",
                                  "amount": 25.50,
                                  "incurredOn": "2026-12-05"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        String expenseId = objectMapper.readTree(staffCreated.getResponse().getContentAsString()).get("id").asText();

        // STAFF cannot update or cancel/delete expenses -> 403 Forbidden
        mockMvc.perform(put("/api/v1/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "category": "Supplies",
                                  "title": "Tamper",
                                  "amount": 5.00,
                                  "incurredOn": "2026-12-05"
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/expenses/" + expenseId + "/cancel")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Unauthorized attempt"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());

        // Business B cannot read, edit, or cancel Business A's expense -> 404 Not Found
        mockMvc.perform(get("/api/v1/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + ownerB.token()))
                .andExpect(status().isNotFound());

        // OWNER of Business A soft-deactivates via DELETE
        mockMvc.perform(delete("/api/v1/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + ownerA.token())
                        .param("reason", "Reclassified entry"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("Reclassified entry"));
    }
}
