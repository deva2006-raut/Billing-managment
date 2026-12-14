package com.smartbiz.core.billing.dto;

import com.smartbiz.core.domain.model.Invoice;
import com.smartbiz.core.domain.model.InvoiceStatus;
import com.smartbiz.core.domain.model.Payment;
import com.smartbiz.core.domain.model.PaymentMethod;
import com.smartbiz.core.domain.model.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID id,
        UUID invoiceId,
        String invoiceNumber,
        InvoiceStatus invoiceStatus,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        PaymentStatus status,
        boolean countsTowardActiveCollections,
        boolean refundSupported,
        String accountingNote,
        String referenceCode,
        String notes,
        UUID recordedByUserId,
        String recordedByName,
        Instant paidAt,
        Instant createdAt
) {
    private static final String CANCELLED_ACCOUNTING_NOTE =
            "Historical payment on cancelled invoice. Excluded from active revenue and cash-collected analytics; automated refund processing is not supported.";

    public static PaymentResponse from(Payment payment, Invoice invoice, String recordedByName) {
        InvoiceStatus invStatus = invoice != null ? invoice.getStatus() : null;
        String invNumber = invoice != null ? invoice.getInvoiceNumber() : "INV";
        return from(payment, invNumber, invStatus, recordedByName);
    }

    public static PaymentResponse from(
            Payment payment,
            String invoiceNumber,
            InvoiceStatus invoiceStatus,
            String recordedByName
    ) {
        boolean isCancelled = invoiceStatus == InvoiceStatus.CANCELLED || invoiceStatus == InvoiceStatus.VOID;
        boolean countsTowardActive = payment.getStatus() == PaymentStatus.COMPLETED
                && !isCancelled
                && invoiceStatus != InvoiceStatus.DRAFT
                && invoiceStatus != null;
        String note = isCancelled ? CANCELLED_ACCOUNTING_NOTE : null;

        return new PaymentResponse(
                payment.getId(),
                payment.getInvoiceId(),
                invoiceNumber,
                invoiceStatus,
                payment.getAmount(),
                payment.getPaymentMethod(),
                payment.getStatus(),
                countsTowardActive,
                false,
                note,
                payment.getReferenceCode(),
                payment.getNotes(),
                payment.getRecordedByUserId(),
                recordedByName,
                payment.getPaidAt(),
                payment.getCreatedAt()
        );
    }
}
