package com.smartbiz.core.business;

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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BusinessIsolationAndRbacIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    private record TestUserSession(String email, String token, String businessId) {}

    private TestUserSession registerUser(String fullName, String businessName) throws Exception {
        String email = fullName.toLowerCase().replace(" ", ".") + "+" + UUID.randomUUID() + "@smartbiz.test";
        String body = businessName == null
                ? """
                  {"fullName": "%s", "email": "%s", "password": "Password123!"}
                  """.formatted(fullName, email)
                : """
                  {"fullName": "%s", "email": "%s", "password": "Password123!", "businessName": "%s"}
                  """.formatted(fullName, email, businessName);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        String token = json.get("accessToken").asText();
        JsonNode bizNode = json.get("user").get("activeBusinessId");
        String businessId = (bizNode != null && !bizNode.isNull()) ? bizNode.asText() : null;
        return new TestUserSession(email, token, businessId);
    }

    private String loginAndGetToken(String email) throws Exception {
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
    void enforcesStrictCrossBusinessIsolationAndRoleHierarchy() throws Exception {
        // User A registers without a business and completes onboarding via POST /api/v1/businesses
        TestUserSession ownerAInit = registerUser("Owner Alpha", null);
        MvcResult onboardResult = mockMvc.perform(post("/api/v1/businesses")
                        .header("Authorization", "Bearer " + ownerAInit.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Alpha Trading Co",
                                  "currencyCode": "USD",
                                  "taxRatePercent": 10.00,
                                  "invoicePrefix": "ALP"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.business.name").value("Alpha Trading Co"))
                .andExpect(jsonPath("$.business.callerRole").value("OWNER"))
                .andExpect(jsonPath("$.auth.user.activeRole").value("OWNER"))
                .andReturn();

        JsonNode onboardJson = objectMapper.readTree(onboardResult.getResponse().getContentAsString());
        String bizAId = onboardJson.get("business").get("id").asText();
        String ownerAToken = onboardJson.get("auth").get("accessToken").asText();

        // Owner B has a separate business B
        TestUserSession ownerB = registerUser("Owner Beta", "Beta Holdings");

        // Cross-business isolation: Owner A MUST NOT access or switch into Business B
        mockMvc.perform(get("/api/v1/businesses/" + ownerB.businessId())
                        .header("Authorization", "Bearer " + ownerAToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/businesses/" + ownerB.businessId() + "/members")
                        .header("Authorization", "Bearer " + ownerAToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/auth/switch-business")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"businessId": "%s"}
                                """.formatted(ownerB.businessId())))
                .andExpect(status().isForbidden());

        // Register Staff and Admin users, then have Owner A add them to Business A
        TestUserSession staffUser = registerUser("Staff Member", null);
        TestUserSession adminUser = registerUser("Admin Member", null);

        MvcResult addStaffRes = mockMvc.perform(post("/api/v1/businesses/" + bizAId + "/members")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(staffUser.email())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("STAFF"))
                .andReturn();

        String staffMembershipId = objectMapper.readTree(addStaffRes.getResponse().getContentAsString())
                .get("membershipId").asText();

        mockMvc.perform(post("/api/v1/businesses/" + bizAId + "/members")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "ADMIN"}
                                """.formatted(adminUser.email())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        String staffToken = loginAndGetToken(staffUser.email());
        String adminToken = loginAndGetToken(adminUser.email());

        // STAFF can read Business A, but CANNOT add members or update roles
        mockMvc.perform(get("/api/v1/businesses/" + bizAId)
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.callerRole").value("STAFF"));

        mockMvc.perform(post("/api/v1/businesses/" + bizAId + "/members")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(ownerB.email())))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/businesses/" + bizAId + "/members/" + staffMembershipId + "/role")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role": "ADMIN"}
                                """))
                .andExpect(status().isForbidden());

        // ADMIN cannot grant OWNER role or change existing member roles
        mockMvc.perform(post("/api/v1/businesses/" + bizAId + "/members")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "OWNER"}
                                """.formatted(ownerB.email())))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/businesses/" + bizAId + "/members/" + staffMembershipId + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role": "ADMIN"}
                                """))
                .andExpect(status().isForbidden());

        // OWNER can promote STAFF -> ADMIN
        mockMvc.perform(patch("/api/v1/businesses/" + bizAId + "/members/" + staffMembershipId + "/role")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role": "ADMIN"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }
}
