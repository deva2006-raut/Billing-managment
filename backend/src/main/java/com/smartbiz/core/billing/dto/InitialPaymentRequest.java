package com.smartbiz.core.billing.dto;

import com.smartbiz.core.domain.model.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record InitialPaymentRequest(
        @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "0.01", message = "Payment amount must be greater than zero")
        BigDecimal amount,

        @NotNull(message = "Payment method is required")
        PaymentMethod paymentMethod,

        @Size(max = 100, message = "Reference code must not exceed 100 characters")
        String referenceCode,

        @Size(max = 500, message = "Payment notes must not exceed 500 characters")
        String notes
) {
}
