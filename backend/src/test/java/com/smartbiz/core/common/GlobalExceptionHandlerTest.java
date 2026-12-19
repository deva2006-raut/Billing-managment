package com.smartbiz.core.common;

import com.smartbiz.core.health.HealthResponse;
import com.smartbiz.core.health.HealthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    @Test
    void handleGenericExceptionMasksInternalDetails() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/test");

        ProblemDetail problem = handler.handleGeneric(new RuntimeException("sensitive sql error"), request);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
        assertThat(problem.getTitle()).isEqualTo("Internal Server Error");
        assertThat(problem.getDetail()).isEqualTo("An unexpected internal error occurred.");
        assertThat(problem.getInstance().toString()).isEqualTo("/api/v1/test");
    }

    @Test
    void handleDataIntegrityViolationReturnsConflictWithoutLeakingDatabaseDetails() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/customers");

        ProblemDetail problem = handler.handleDataIntegrity(
                new DataIntegrityViolationException("duplicate key value violates unique constraint"),
                request
        );

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(problem.getTitle()).isEqualTo("Conflict");
        assertThat(problem.getDetail()).isEqualTo("The request conflicts with existing data.");
        assertThat(problem.getInstance().toString()).isEqualTo("/api/v1/customers");
    }

    @Test
    @SuppressWarnings("unchecked")
    void healthServiceReportsDegradedWhenDatabaseUnreachable() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject("SELECT 1", Integer.class))
                .thenThrow(new DataAccessResourceFailureException("connection refused"));

        ObjectProvider<JdbcTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(jdbcTemplate);

        HealthService service = new HealthService(provider, "smartbiz-backend", "0.1.0");
        HealthResponse response = service.checkHealth();

        assertThat(response.status()).isEqualTo("DEGRADED");
        assertThat(response.database()).isEqualTo("DOWN");
    }

    @Test
    @SuppressWarnings("unchecked")
    void healthServiceReportsDegradedWhenDatasourceNotConfigured() {
        ObjectProvider<JdbcTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);

        HealthService service = new HealthService(provider, "smartbiz-backend", "0.1.0");
        HealthResponse response = service.checkHealth();

        assertThat(response.status()).isEqualTo("DEGRADED");
        assertThat(response.database()).isEqualTo("NOT_CONFIGURED");
    }
}
