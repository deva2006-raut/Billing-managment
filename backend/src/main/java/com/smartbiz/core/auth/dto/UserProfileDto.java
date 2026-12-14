package com.smartbiz.core.auth.dto;

import com.smartbiz.core.domain.model.Role;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record UserProfileDto(
        UUID id,
        String fullName,
        String email,
        UUID activeBusinessId,
        Role activeRole,
        List<MembershipSummaryDto> memberships,
        Instant createdAt,
        Instant lastLoginAt
) {
}
