package com.smartbiz.core.billing.dto;

import com.smartbiz.core.domain.model.InvoiceStatus;
import com.smartbiz.core.domain.model.SupplyType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record InvoiceResponse(
        UUID id,
        String invoiceNumber,
        InvoiceStatus status,
        SupplyType supplyType,
        String currencyCode,
        UUID customerId,
        String businessName,
        String businessAddress,
        String businessPhone,
        String businessEmail,
        String businessGstin,
        String businessStateCode,
        String customerName,
        String customerPhone,
        String customerEmail,
        String customerAddress,
        String customerGstin,
        String customerStateCode,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal taxableAmount,
        BigDecimal cgstAmount,
        BigDecimal sgstAmount,
        BigDecimal igstAmount,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        BigDecimal paidAmount,
        BigDecimal balanceDue,
        boolean stockDeducted,
        String idempotencyKey,
        String notes,
        Instant issuedAt,
        Instant cancelledAt,
        String cancellationReason,
        Instant createdAt,
        Instant updatedAt,
        List<InvoiceItemResponse> items,
        List<PaymentResponse> payments
) {
}
