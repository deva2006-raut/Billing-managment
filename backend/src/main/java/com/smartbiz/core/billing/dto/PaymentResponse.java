package com.smartbiz.core.billing.dto;

import com.smartbiz.core.domain.model.PaymentMethod;
import com.smartbiz.core.domain.model.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID id,
        UUID invoiceId,
        String invoiceNumber,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        PaymentStatus status,
        String referenceCode,
        String notes,
        UUID recordedByUserId,
        String recordedByName,
        Instant paidAt,
        Instant createdAt
) {
}
