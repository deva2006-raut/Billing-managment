package com.smartbiz.core.business.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateBusinessRequest(
        @NotBlank(message = "Business name is required")
        @Size(min = 2, max = 150, message = "Business name must be between 2 and 150 characters")
        String name,

        @Pattern(regexp = "^[A-Za-z]{3}$", message = "Currency code must be a 3-letter ISO code (e.g. USD, INR)")
        String currencyCode,

        @DecimalMin(value = "0.00", message = "Tax rate cannot be negative")
        @DecimalMax(value = "100.00", message = "Tax rate cannot exceed 100%")
        BigDecimal taxRatePercent,

        @Size(min = 1, max = 20, message = "Invoice prefix must be 1 to 20 characters")
        String invoicePrefix,

        @Size(max = 500)
        String address,

        @Size(max = 30)
        String phone,

        @Email(message = "Invalid business email")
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
    public CreateBusinessRequest(
            String name,
            String currencyCode,
            BigDecimal taxRatePercent,
            String invoicePrefix,
            String address,
            String phone,
            String email
    ) {
        this(name, currencyCode, taxRatePercent, invoicePrefix, address, phone, email, null, null);
    }
}
