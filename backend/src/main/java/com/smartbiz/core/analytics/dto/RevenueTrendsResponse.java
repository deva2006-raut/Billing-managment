package com.smartbiz.core.analytics.dto;

import java.math.BigDecimal;
import java.util.List;

public record RevenueTrendsResponse(
        String currencyCode,
        DateRangeMetadata period,
        String granularity,
        List<TrendPoint> points
) {
    public record TrendPoint(
            String label,
            BigDecimal netRevenue,
            BigDecimal grossSales,
            BigDecimal expenses,
            BigDecimal grossProfit,
            BigDecimal netProfit,
            boolean profitAvailable,
            long invoiceCount
    ) {
    }
}
