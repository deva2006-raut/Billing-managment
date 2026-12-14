package com.smartbiz.core.billing.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record InvoiceItemResponse(
        UUID id,
        UUID productId,
        String productName,
        String sku,
        String unit,
        BigDecimal unitPrice,
        BigDecimal costPriceSnapshot,
        int quantity,
        boolean taxInclusive,
        BigDecimal taxRatePercent,
        BigDecimal discountAmount,
        BigDecimal taxableAmount,
        BigDecimal cgstAmount,
        BigDecimal sgstAmount,
        BigDecimal igstAmount,
        BigDecimal taxAmount,
        BigDecimal lineTotal
) {
    public InvoiceItemResponse(
            UUID id,
            UUID productId,
            String productName,
            String sku,
            String unit,
            BigDecimal unitPrice,
            int quantity,
            boolean taxInclusive,
            BigDecimal taxRatePercent,
            BigDecimal discountAmount,
            BigDecimal taxableAmount,
            BigDecimal cgstAmount,
            BigDecimal sgstAmount,
            BigDecimal igstAmount,
            BigDecimal taxAmount,
            BigDecimal lineTotal
    ) {
        this(id, productId, productName, sku, unit, unitPrice, null, quantity, taxInclusive,
                taxRatePercent, discountAmount, taxableAmount, cgstAmount, sgstAmount,
                igstAmount, taxAmount, lineTotal);
    }
}
