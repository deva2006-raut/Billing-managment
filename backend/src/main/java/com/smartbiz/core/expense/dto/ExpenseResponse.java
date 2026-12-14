package com.smartbiz.core.expense.dto;

import com.smartbiz.core.domain.model.ExpenseStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ExpenseResponse(
        UUID id,
        String category,
        String title,
        BigDecimal amount,
        LocalDate incurredOn,
        String notes,
        ExpenseStatus status,
        UUID recordedByUserId,
        String recordedByName,
        Instant cancelledAt,
        UUID cancelledByUserId,
        String cancellationReason,
        Instant createdAt,
        Instant updatedAt
) {
}
