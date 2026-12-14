package com.smartbiz.core.billing;

import com.smartbiz.core.billing.dto.CancelInvoiceRequest;
import com.smartbiz.core.billing.dto.CheckoutRequest;
import com.smartbiz.core.billing.dto.InvoiceResponse;
import com.smartbiz.core.billing.dto.PaymentResponse;
import com.smartbiz.core.billing.dto.RecordPaymentRequest;
import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.domain.model.BusinessMembership;
import com.smartbiz.core.domain.model.InvoiceStatus;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.security.BusinessAccessGuard;
import com.smartbiz.core.security.SmartBizPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/invoices")
public class InvoiceController {

    private final BillingService billingService;
    private final PaymentService paymentService;
    private final BusinessAccessGuard accessGuard;

    public InvoiceController(
            BillingService billingService,
            PaymentService paymentService,
            BusinessAccessGuard accessGuard
    ) {
        this.billingService = billingService;
        this.paymentService = paymentService;
        this.accessGuard = accessGuard;
    }

    @GetMapping
    public ResponseEntity<PageResponse<InvoiceResponse>> listInvoices(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) InvoiceStatus status,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        return ResponseEntity.ok(
                billingService.listInvoices(
                        membership.getBusiness().getId(),
                        search,
                        status,
                        customerId,
                        from,
                        to,
                        page,
                        size
                )
        );
    }

    @PostMapping
    public ResponseEntity<InvoiceResponse> createInvoice(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @Valid @RequestBody CheckoutRequest request
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        InvoiceResponse created = billingService.createInvoice(
                membership.getBusiness().getId(),
                principal.userId(),
                membership.getRole(),
                request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<InvoiceResponse> getInvoice(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        boolean includeCost = membership.getRole() != Role.STAFF;
        return ResponseEntity.ok(billingService.getInvoice(membership.getBusiness().getId(), id, includeCost));
    }

    @PostMapping("/{id}/issue")
    public ResponseEntity<InvoiceResponse> issueInvoice(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        boolean includeCost = membership.getRole() != Role.STAFF;
        return ResponseEntity.ok(
                billingService.issueDraftInvoice(membership.getBusiness().getId(), principal.userId(), id, includeCost)
        );
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<InvoiceResponse> cancelInvoice(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody CancelInvoiceRequest request
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                billingService.cancelInvoice(membership.getBusiness().getId(), principal.userId(), id, request)
        );
    }

    @GetMapping(value = "/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadInvoicePdf(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        InvoiceResponse invoice = billingService.getInvoice(membership.getBusiness().getId(), id);
        byte[] pdfBytes = billingService.generateInvoicePdf(membership.getBusiness().getId(), id);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(
                ContentDisposition.attachment()
                        .filename(invoice.invoiceNumber() + ".pdf")
                        .build()
        );
        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }

    @PostMapping("/{id}/payments")
    public ResponseEntity<PaymentResponse> recordPayment(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody RecordPaymentRequest request
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        PaymentResponse recorded = paymentService.recordPayment(
                membership.getBusiness().getId(),
                principal.userId(),
                id,
                request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(recorded);
    }
}
