package com.smartbiz.core.billing.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record CheckoutLineItemRequest(
        @NotNull(message = "Product ID is required")
        UUID productId,

        @Min(value = 1, message = "Quantity must be at least 1")
        @Max(value = 1_000_000, message = "Quantity exceeds maximum allowed per line")
        int quantity,

        @DecimalMin(value = "0.00", message = "Line discount cannot be negative")
        BigDecimal discountAmount
) {
}
