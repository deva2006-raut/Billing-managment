package com.smartbiz.core.analytics.dto;

import com.smartbiz.core.common.PageResponse;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record GstAnalyticsResponse(
        String currencyCode,
        DateRangeMetadata period,
        long invoiceCount,
        BigDecimal totalTaxableAmount,
        BigDecimal totalCgstAmount,
        BigDecimal totalSgstAmount,
        BigDecimal totalIgstAmount,
        BigDecimal totalTaxCollected,
        BigDecimal totalInvoiceAmount,
        List<RateSlabSummary> rateSlabBreakdown,
        PageResponse<InvoiceTaxRow> invoices
) {
    public record RateSlabSummary(
            BigDecimal taxRatePercent,
            BigDecimal taxableAmount,
            BigDecimal cgstAmount,
            BigDecimal sgstAmount,
            BigDecimal igstAmount,
            BigDecimal totalTax
    ) {
    }

    public record InvoiceTaxRow(
            UUID invoiceId,
            String invoiceNumber,
            Instant issuedAt,
            String customerName,
            String customerGstin,
            String supplyType,
            String status,
            BigDecimal taxableAmount,
            BigDecimal cgstAmount,
            BigDecimal sgstAmount,
            BigDecimal igstAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount
    ) {
    }
}
