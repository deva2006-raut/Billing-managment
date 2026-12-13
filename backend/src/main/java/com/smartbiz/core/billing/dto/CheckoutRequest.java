package com.smartbiz.core.billing.dto;

import com.smartbiz.core.domain.model.InvoiceStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CheckoutRequest(
        UUID customerId,

        @NotEmpty(message = "At least one product item is required")
        @Valid
        List<CheckoutLineItemRequest> items,

        @DecimalMin(value = "0.00", message = "Invoice discount cannot be negative")
        BigDecimal discountAmount,

        @Size(max = 50, message = "Supply state code must not exceed 50 characters")
        String supplyStateCode,

        @Size(max = 100, message = "Idempotency key must not exceed 100 characters")
        String idempotencyKey,

        InvoiceStatus status,

        @Size(max = 500, message = "Notes must not exceed 500 characters")
        String notes,

        @Valid
        InitialPaymentRequest initialPayment
) {
}
