package com.smartbiz.core.common;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityHeadersIntegrationTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void backendResponsesIncludeRequiredSecurityHeadersWithoutDuplicates() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andReturn();

        assertSingleHeader(result, "X-Content-Type-Options", "nosniff");
        assertSingleHeader(result, "X-Frame-Options", "DENY");
        assertSingleHeader(result, "Referrer-Policy", "strict-origin-when-cross-origin");
        assertSingleHeader(result, "Permissions-Policy", "camera=(), microphone=(), geolocation=()");
    }

    private void assertSingleHeader(MvcResult result, String name, String expectedValue) {
        List<String> values = result.getResponse().getHeaders(name);
        assertThat(values).containsExactly(expectedValue);
    }
}
