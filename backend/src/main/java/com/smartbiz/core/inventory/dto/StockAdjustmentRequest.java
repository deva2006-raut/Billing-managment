package com.smartbiz.core.inventory.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record StockAdjustmentRequest(
        @NotNull(message = "Product ID is required")
        UUID productId,

        @NotNull(message = "New quantity is required")
        @Min(value = 0, message = "Stock quantity cannot be negative")
        Integer newQuantity,

        @NotBlank(message = "Adjustment reason is required")
        @Size(max = 500, message = "Reason must not exceed 500 characters")
        String reason,

        @Size(max = 50, message = "Reference type must not exceed 50 characters")
        String referenceType,

        UUID referenceId
) {
}
