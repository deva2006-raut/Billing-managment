package com.smartbiz.core.business;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbiz.core.domain.model.User;
import com.smartbiz.core.domain.repository.UserRepository;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MemberEnumerationIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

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
    void addMemberReturnsSameSafeNotFoundForUnknownAndInactiveEmails() throws Exception {
        UserSession owner = registerUser("Enum Owner", "Enum Store");
        UserSession activeUser = registerUser("Enum Active", null);
        UserSession inactiveUser = registerUser("Enum Inactive", null);
        User inactiveEntity = userRepository.findByEmailIgnoreCase(inactiveUser.email()).orElseThrow();
        inactiveEntity.setActive(false);
        userRepository.save(inactiveEntity);

        // Existing active user can still be added.
        mockMvc.perform(post("/api/v1/businesses/" + owner.businessId() + "/members")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(activeUser.email())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("STAFF"));

        String unknownEmail = "unknown." + UUID.randomUUID() + "@smartbiz.test";
        MvcResult unknown = mockMvc.perform(post("/api/v1/businesses/" + owner.businessId() + "/members")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(unknownEmail)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value("No eligible user was found for this email."))
                .andReturn();
        assertThat(unknown.getResponse().getContentAsString()).doesNotContain(unknownEmail);

        MvcResult inactive = mockMvc.perform(post("/api/v1/businesses/" + owner.businessId() + "/members")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(inactiveUser.email())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value("No eligible user was found for this email."))
                .andReturn();
        assertThat(inactive.getResponse().getContentAsString()).doesNotContain(inactiveUser.email());

        JsonNode unknownJson = objectMapper.readTree(unknown.getResponse().getContentAsString());
        JsonNode inactiveJson = objectMapper.readTree(inactive.getResponse().getContentAsString());
        assertThat(inactiveJson.get("status").asInt()).isEqualTo(unknownJson.get("status").asInt());
        assertThat(inactiveJson.get("title").asText()).isEqualTo(unknownJson.get("title").asText());
        assertThat(inactiveJson.get("detail").asText()).isEqualTo(unknownJson.get("detail").asText());

        // STAFF cannot probe emails: role check happens before user lookup.
        String staffToken = loginToken(activeUser.email());
        mockMvc.perform(post("/api/v1/businesses/" + owner.businessId() + "/members")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(unknownEmail)))
                .andExpect(status().isForbidden());

        // Unknown business IDs do not reveal whether the business exists.
        mockMvc.perform(post("/api/v1/businesses/" + UUID.randomUUID() + "/members")
                        .header("Authorization", "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "role": "STAFF"}
                                """.formatted(unknownEmail)))
                .andExpect(status().isForbidden());
    }
}
