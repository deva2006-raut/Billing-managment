package com.smartbiz.core.customer.dto;

import java.time.Instant;
import java.util.UUID;

public record CustomerResponse(
        UUID id,
        String customerCode,
        String name,
        String email,
        String phone,
        String address,
        String gstin,
        String stateCode,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
