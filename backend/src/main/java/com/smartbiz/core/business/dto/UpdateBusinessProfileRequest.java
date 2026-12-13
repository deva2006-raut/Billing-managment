package com.smartbiz.core.business.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateBusinessProfileRequest(
        @NotBlank(message = "Business name is required")
        @Size(min = 2, max = 150)
        String name,

        @DecimalMin(value = "0.00")
        @DecimalMax(value = "100.00")
        BigDecimal taxRatePercent,

        @Size(min = 1, max = 20)
        String invoicePrefix,

        @Size(max = 500)
        String address,

        @Size(max = 30)
        String phone,

        @Email
        @Size(max = 255)
        String email,

        @Pattern(
                regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$",
                message = "GSTIN must be a valid 15-character uppercase GST identification number"
        )
        String gstin,

        @Size(max = 50)
        String stateCode
) {
}
