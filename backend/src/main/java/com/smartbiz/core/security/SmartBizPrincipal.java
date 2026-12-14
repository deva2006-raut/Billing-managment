package com.smartbiz.core.security;

import com.smartbiz.core.domain.model.Role;

import java.util.UUID;

/**
 * Authenticated user context bound to SecurityContextHolder per request.
 */
public record SmartBizPrincipal(
        UUID userId,
        String email,
        String fullName,
        UUID activeBusinessId,
        Role activeRole
) {
}
