package com.smartbiz.core.customer;

import com.smartbiz.core.billing.BillingService;
import com.smartbiz.core.billing.dto.InvoiceResponse;
import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.customer.dto.CreateCustomerRequest;
import com.smartbiz.core.customer.dto.CustomerResponse;
import com.smartbiz.core.customer.dto.UpdateCustomerRequest;
import com.smartbiz.core.domain.model.BusinessMembership;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.security.BusinessAccessGuard;
import com.smartbiz.core.security.SmartBizPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

    private final CustomerService customerService;
    private final BillingService billingService;
    private final BusinessAccessGuard accessGuard;

    public CustomerController(
            CustomerService customerService,
            BillingService billingService,
            BusinessAccessGuard accessGuard
    ) {
        this.customerService = customerService;
        this.billingService = billingService;
        this.accessGuard = accessGuard;
    }

    @GetMapping
    public ResponseEntity<PageResponse<CustomerResponse>> listCustomers(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        return ResponseEntity.ok(
                customerService.listCustomers(membership.getBusiness().getId(), search, active, page, size)
        );
    }

    @PostMapping
    public ResponseEntity<CustomerResponse> createCustomer(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @Valid @RequestBody CreateCustomerRequest request
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        CustomerResponse created = customerService.createCustomer(membership.getBusiness().getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<CustomerResponse> getCustomer(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        return ResponseEntity.ok(customerService.getCustomer(membership.getBusiness().getId(), id));
    }

    @GetMapping("/{id}/invoices")
    public ResponseEntity<PageResponse<InvoiceResponse>> getCustomerPurchaseHistory(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        UUID businessId = membership.getBusiness().getId();
        customerService.getCustomer(businessId, id);
        return ResponseEntity.ok(
                billingService.listInvoices(businessId, null, null, id, null, null, page, size)
        );
    }

    @PutMapping("/{id}")
    public ResponseEntity<CustomerResponse> updateCustomer(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateCustomerRequest request
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        return ResponseEntity.ok(
                customerService.updateCustomer(membership.getBusiness().getId(), id, membership.getRole(), request)
        );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<CustomerResponse> deactivateCustomer(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(customerService.deactivateCustomer(membership.getBusiness().getId(), id));
    }
}
