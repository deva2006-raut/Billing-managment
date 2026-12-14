package com.smartbiz.core.analytics.dto;

import java.math.BigDecimal;
import java.util.List;

public record ProfitAnalyticsResponse(
        String currencyCode,
        DateRangeMetadata period,
        BigDecimal netRevenue,
        BigDecimal grossSales,
        BigDecimal cogs,
        BigDecimal grossProfit,
        BigDecimal totalExpenses,
        BigDecimal netProfit,
        BigDecimal grossMarginPercent,
        BigDecimal netMarginPercent,
        boolean profitAvailable,
        int totalSoldItemsCount,
        int itemsWithCostCount,
        BigDecimal costCoveragePercent,
        String profitUnavailableReason,
        List<String> methodologyNotes,
        List<MonthlyProfitComparison> monthlyComparison
) {
    public record MonthlyProfitComparison(
            String monthLabel,
            BigDecimal netRevenue,
            BigDecimal cogs,
            BigDecimal expenses,
            BigDecimal grossProfit,
            BigDecimal netProfit,
            boolean profitAvailable
    ) {
    }
}
