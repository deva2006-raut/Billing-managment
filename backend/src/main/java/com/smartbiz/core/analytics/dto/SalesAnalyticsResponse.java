package com.smartbiz.core.analytics.dto;

import java.math.BigDecimal;
import java.util.List;

public record SalesAnalyticsResponse(
        String currencyCode,
        DateRangeMetadata period,
        BigDecimal totalSales,
        BigDecimal netRevenue,
        BigDecimal taxAmount,
        BigDecimal discountAmount,
        BigDecimal averageOrderValue,
        long totalInvoices,
        long paidInvoices,
        long partiallyPaidInvoices,
        long unpaidIssuedInvoices,
        long cancelledInvoices,
        BigDecimal cancelledSalesAmount,
        BigDecimal previousTotalSales,
        BigDecimal salesGrowthPercent,
        List<CategoryPerformance> categoryPerformance,
        List<SalesBucket> dailySales,
        List<SalesBucket> weeklySales,
        List<SalesBucket> monthlySales
) {
    public record CategoryPerformance(
            String categoryName,
            long unitsSold,
            BigDecimal netRevenue,
            BigDecimal grossSales
    ) {
    }

    public record SalesBucket(
            String periodLabel,
            long invoiceCount,
            BigDecimal netRevenue,
            BigDecimal grossSales,
            BigDecimal taxAmount
    ) {
    }
}
