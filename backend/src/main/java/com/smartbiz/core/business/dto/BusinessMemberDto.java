package com.smartbiz.core.business.dto;

import com.smartbiz.core.domain.model.Role;

import java.time.Instant;
import java.util.UUID;

public record BusinessMemberDto(
        UUID membershipId,
        UUID userId,
        String fullName,
        String email,
        Role role,
        boolean active,
        Instant joinedAt
) {
}
