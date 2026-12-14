package com.smartbiz.core.billing;

import com.smartbiz.core.billing.dto.PaymentResponse;
import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.domain.model.BusinessMembership;
import com.smartbiz.core.domain.model.InvoiceStatus;
import com.smartbiz.core.domain.model.PaymentMethod;
import com.smartbiz.core.security.BusinessAccessGuard;
import com.smartbiz.core.security.SmartBizPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService paymentService;
    private final BusinessAccessGuard accessGuard;

    public PaymentController(PaymentService paymentService, BusinessAccessGuard accessGuard) {
        this.paymentService = paymentService;
        this.accessGuard = accessGuard;
    }

    /**
     * Lists recorded payment history for the authenticated business.
     *
     * <p>Filter semantics:
     * <ul>
     *   <li>{@code includeCancelledInvoices=true} (default): preserves full historical audit trail,
     *       marking cancelled-invoice rows with {@code countsTowardActiveCollections=false} and an {@code accountingNote}.</li>
     *   <li>{@code includeCancelledInvoices=false}: excludes {@code CANCELLED}/{@code VOID}/{@code DRAFT} invoices
     *       to align directly with active cash-collected analytics totals.</li>
     *   <li>{@code invoiceStatus}: restricts results to payments linked to invoices in the given status
     *       (when explicitly set, overrides {@code includeCancelledInvoices} exclusions).</li>
     * </ul>
     */
    @GetMapping
    public ResponseEntity<PageResponse<PaymentResponse>> listPayments(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) UUID invoiceId,
            @RequestParam(required = false) PaymentMethod method,
            @RequestParam(required = false) InvoiceStatus invoiceStatus,
            @RequestParam(defaultValue = "true") boolean includeCancelledInvoices,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        return ResponseEntity.ok(
                paymentService.listPayments(
                        membership.getBusiness().getId(),
                        invoiceId,
                        method,
                        invoiceStatus,
                        includeCancelledInvoices,
                        from,
                        to,
                        page,
                        size
                )
        );
    }
}
