package com.smartbiz.core.analytics.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record InventoryAnalyticsResponse(
        String currencyCode,
        DateRangeMetadata period,
        long totalActiveProducts,
        long totalUnitsOnHand,
        long lowStockCount,
        long outOfStockCount,
        BigDecimal totalRetailValuation,
        BigDecimal totalCostValuation,
        Integer productsWithCostCount,
        BigDecimal costValuationCoveragePercent,
        long stockInUnitsInPeriod,
        long stockOutUnitsInPeriod,
        long adjustmentEventsInPeriod,
        long returnUnitsInPeriod,
        boolean movementDataSufficient,
        String movementDataNote,
        List<StockAlertItem> lowStockProducts,
        List<StockAlertItem> outOfStockProducts,
        List<ProductVelocityItem> fastMovingProducts,
        List<ProductVelocityItem> slowMovingProducts,
        List<MovementTrendBucket> movementTrends
) {
    public record StockAlertItem(
            UUID productId,
            String name,
            String sku,
            String categoryName,
            int stockQuantity,
            int reorderLevel,
            String unit,
            BigDecimal sellingPrice,
            BigDecimal costPrice
    ) {
    }

    public record ProductVelocityItem(
            UUID productId,
            String name,
            String sku,
            String categoryName,
            long unitsOutInPeriod,
            int currentStock,
            BigDecimal retailValueOnHand
    ) {
    }

    public record MovementTrendBucket(
            String dateLabel,
            long stockInUnits,
            long stockOutUnits,
            long returnUnits,
            long adjustmentEvents
    ) {
    }
}
