package com.smartbiz.core.analytics.dto;

import com.smartbiz.core.common.PageResponse;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CustomerAnalyticsResponse(
        String currencyCode,
        DateRangeMetadata period,
        long totalActiveCustomers,
        long customersWithOrdersInPeriod,
        long repeatCustomersCount,
        long oneTimeCustomersCount,
        long newCustomersInPeriod,
        long returningCustomersInPeriod,
        BigDecimal totalIdentifiedCustomerSpend,
        BigDecimal walkInSpend,
        BigDecimal averageCustomerOrderValue,
        PageResponse<TopCustomerRow> topCustomers
) {
    public record TopCustomerRow(
            UUID customerId,
            String customerCode,
            String customerName,
            String phone,
            String gstin,
            long orderCountInPeriod,
            long lifetimeOrderCount,
            BigDecimal totalSpendInPeriod,
            BigDecimal averageOrderValue,
            BigDecimal outstandingBalance,
            Instant lastOrderAt,
            boolean repeatCustomer
    ) {
    }
}
