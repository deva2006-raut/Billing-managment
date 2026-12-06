package com.smartbiz.core.health;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Checks application and database readiness without failing /api/v1/health with HTTP 500
 * when the database probe fails.
 */
@Service
public class HealthService {

    private static final Logger log = LoggerFactory.getLogger(HealthService.class);

    private final JdbcTemplate jdbcTemplate;
    private final String applicationName;
    private final String version;

    public HealthService(
            ObjectProvider<JdbcTemplate> jdbcTemplateProvider,
            @Value("${spring.application.name}") String applicationName,
            @Value("${smartbiz.version}") String version
    ) {
        this.jdbcTemplate = jdbcTemplateProvider.getIfAvailable();
        this.applicationName = applicationName;
        this.version = version;
    }

    public HealthResponse checkHealth() {
        String dbStatus = checkDatabase();
        String overallStatus = "UP".equals(dbStatus) ? "UP" : "DEGRADED";
        return new HealthResponse(
                overallStatus,
                applicationName,
                version,
                dbStatus,
                Instant.now()
        );
    }

    private String checkDatabase() {
        if (jdbcTemplate == null) {
            return "NOT_CONFIGURED";
        }
        try {
            Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return (result != null && result == 1) ? "UP" : "DOWN";
        } catch (Exception ex) {
            log.warn("Database health check failed: {}", ex.getMessage());
            return "DOWN";
        }
    }
}
