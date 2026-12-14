package com.smartbiz.core.product.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ProductResponse(
        UUID id,
        UUID categoryId,
        String categoryName,
        String name,
        String description,
        String sku,
        String barcode,
        BigDecimal costPrice,
        BigDecimal sellingPrice,
        BigDecimal taxRatePercent,
        boolean taxInclusive,
        int stockQuantity,
        int lowStockThreshold,
        boolean lowStock,
        String unit,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
