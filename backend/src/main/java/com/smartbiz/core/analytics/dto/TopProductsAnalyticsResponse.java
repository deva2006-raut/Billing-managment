package com.smartbiz.core.analytics.dto;

import com.smartbiz.core.common.PageResponse;

import java.math.BigDecimal;
import java.util.UUID;

public record TopProductsAnalyticsResponse(
        String currencyCode,
        DateRangeMetadata period,
        PageResponse<ProductPerformance> products
) {
    public record ProductPerformance(
            UUID productId,
            String productName,
            String sku,
            String categoryName,
            long unitsSold,
            BigDecimal netRevenue,
            BigDecimal taxAmount,
            BigDecimal grossSales,
            BigDecimal cogs,
            BigDecimal grossProfit,
            boolean profitAvailable
    ) {
    }
}
