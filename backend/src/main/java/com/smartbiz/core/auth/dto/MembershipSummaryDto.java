package com.smartbiz.core.auth.dto;

import com.smartbiz.core.domain.model.Role;

import java.time.Instant;
import java.util.UUID;

public record MembershipSummaryDto(
        UUID membershipId,
        UUID businessId,
        String businessName,
        String currencyCode,
        Role role,
        Instant joinedAt
) {
}
