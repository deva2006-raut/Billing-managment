package com.smartbiz.core.inventory.dto;

import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.product.dto.ProductResponse;

import java.math.BigDecimal;

public record InventoryOverviewResponse(
        long totalActiveProducts,
        long lowStockCount,
        long outOfStockCount,
        long totalUnitsOnHand,
        BigDecimal totalSellingValue,
        BigDecimal totalCostValue,
        PageResponse<ProductResponse> products
) {
}
