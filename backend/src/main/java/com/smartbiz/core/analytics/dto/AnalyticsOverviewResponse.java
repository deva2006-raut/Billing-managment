package com.smartbiz.core.analytics.dto;

import java.math.BigDecimal;
import java.util.List;

public record AnalyticsOverviewResponse(
        String currencyCode,
        DateRangeMetadata period,
        BigDecimal totalRevenue,
        BigDecimal totalSales,
        BigDecimal taxCollected,
        BigDecimal totalExpenses,
        BigDecimal cogs,
        BigDecimal grossProfit,
        BigDecimal netProfit,
        boolean profitAvailable,
        BigDecimal costCoveragePercent,
        String profitUnavailableReason,
        BigDecimal averageOrderValue,
        long totalInvoices,
        long cancelledInvoices,
        BigDecimal paidAmount,
        BigDecimal pendingAmount,
        BigDecimal cashCollectedInPeriod,
        BigDecimal previousTotalSales,
        BigDecimal salesGrowthPercent,
        List<PaymentStatusSlice> paymentStatusDistribution
) {
    public record PaymentStatusSlice(
            String status,
            long invoiceCount,
            BigDecimal amount
    ) {
    }
}
