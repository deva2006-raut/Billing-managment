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
}
