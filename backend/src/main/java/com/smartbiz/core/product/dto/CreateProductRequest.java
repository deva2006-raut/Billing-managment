package com.smartbiz.core.product.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateProductRequest(
        UUID categoryId,

        @NotBlank(message = "Product name is required")
        @Size(min = 2, max = 200, message = "Product name must be between 2 and 200 characters")
        String name,

        @Size(max = 1000, message = "Description must not exceed 1000 characters")
        String description,

        @NotBlank(message = "SKU is required")
        @Size(min = 1, max = 64, message = "SKU must not exceed 64 characters")
        String sku,

        @Size(max = 100, message = "Barcode must not exceed 100 characters")
        String barcode,

        @DecimalMin(value = "0.00", message = "Cost price must be non-negative")
        BigDecimal costPrice,

        @NotNull(message = "Selling price is required")
        @DecimalMin(value = "0.00", message = "Selling price must be non-negative")
        BigDecimal sellingPrice,

        @Min(value = 0, message = "Initial stock quantity cannot be negative")
        Integer stockQuantity,

        @Min(value = 0, message = "Low-stock threshold cannot be negative")
        Integer lowStockThreshold,

        @Size(min = 1, max = 32, message = "Unit must be between 1 and 32 characters")
        String unit
) {
}
