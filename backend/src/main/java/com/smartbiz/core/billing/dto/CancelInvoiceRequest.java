package com.smartbiz.core.billing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelInvoiceRequest(
        @NotBlank(message = "Cancellation reason is required")
        @Size(min = 2, max = 500, message = "Cancellation reason must be between 2 and 500 characters")
        String reason
) {
}
