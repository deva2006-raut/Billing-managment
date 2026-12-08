package com.smartbiz.core.business.dto;

import com.smartbiz.core.domain.model.Role;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record BusinessDto(
        UUID id,
        String name,
        String currencyCode,
        BigDecimal taxRatePercent,
        String invoicePrefix,
        String address,
        String phone,
        String email,
        Role callerRole,
        Instant createdAt
) {
}
