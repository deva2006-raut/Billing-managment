package com.smartbiz.core.analytics.dto;

import java.math.BigDecimal;
import java.util.List;

public record ExpenseAnalyticsResponse(
        String currencyCode,
        DateRangeMetadata period,
        BigDecimal totalActiveExpenses,
        long activeExpenseCount,
        long cancelledExpenseCount,
        BigDecimal cancelledExpensesAmount,
        BigDecimal previousActiveExpenses,
        BigDecimal expenseGrowthPercent,
        List<CategoryBreakdown> categoryBreakdown,
        List<MonthlyExpenseTrend> monthlyTrends
) {
    public record CategoryBreakdown(
            String category,
            long expenseCount,
            BigDecimal totalAmount,
            BigDecimal sharePercent
    ) {
    }

    public record MonthlyExpenseTrend(
            String monthLabel,
            BigDecimal activeExpenses,
            BigDecimal netRevenue
    ) {
    }
}
