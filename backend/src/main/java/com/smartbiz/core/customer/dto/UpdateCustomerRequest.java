package com.smartbiz.core.customer.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateCustomerRequest(
        @NotBlank(message = "Customer name is required")
        @Size(min = 2, max = 150, message = "Customer name must be between 2 and 150 characters")
        String name,

        @Email(message = "Invalid customer email format")
        @Size(max = 255, message = "Email must not exceed 255 characters")
        String email,

        @Pattern(
                regexp = "^$|^[+]?[0-9\\s()\\-]{7,20}$",
                message = "Phone number must be 7 to 20 digits (optional +, spaces, dashes, or parentheses)"
        )
        @Size(max = 30, message = "Phone must not exceed 30 characters")
        String phone,

        @Size(max = 500, message = "Billing address must not exceed 500 characters")
        String address,

        @Pattern(
                regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$",
                message = "GSTIN must be a valid 15-character uppercase GST identification number"
        )
        String gstin,

        @Size(max = 50, message = "State code must not exceed 50 characters")
        String stateCode,

        @Size(max = 50, message = "Customer code must not exceed 50 characters")
        String customerCode,

        Boolean active
) {
}
