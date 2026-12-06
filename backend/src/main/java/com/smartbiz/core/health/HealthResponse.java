package com.smartbiz.core.health;

import java.time.Instant;

/**
 * Health check response DTO exposed by /api/v1/health.
 */
public record HealthResponse(
        String status,
        String service,
        String version,
        String database,
        Instant timestamp
) {
}
