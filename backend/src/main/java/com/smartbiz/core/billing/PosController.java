package com.smartbiz.core.billing;

import com.smartbiz.core.billing.dto.CheckoutRequest;
import com.smartbiz.core.billing.dto.InvoiceResponse;
import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.domain.model.BusinessMembership;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.product.ProductService;
import com.smartbiz.core.product.dto.ProductResponse;
import com.smartbiz.core.security.BusinessAccessGuard;
import com.smartbiz.core.security.SmartBizPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/pos")
public class PosController {

    private final ProductService productService;
    private final BillingService billingService;
    private final BusinessAccessGuard accessGuard;

    public PosController(
            ProductService productService,
            BillingService billingService,
            BusinessAccessGuard accessGuard
    ) {
        this.productService = productService;
        this.billingService = billingService;
        this.accessGuard = accessGuard;
    }

    @GetMapping("/products")
    public ResponseEntity<PageResponse<ProductResponse>> listSellableProducts(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        boolean includeCost = membership.getRole() != Role.STAFF;
        return ResponseEntity.ok(
                productService.listProducts(
                        membership.getBusiness().getId(),
                        search,
                        categoryId,
                        true,
                        null,
                        page,
                        size,
                        "name",
                        "asc",
                        includeCost
                )
        );
    }

    @PostMapping("/checkout")
    public ResponseEntity<InvoiceResponse> checkout(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @Valid @RequestBody CheckoutRequest request
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        InvoiceResponse invoice = billingService.posCheckout(
                membership.getBusiness().getId(),
                principal.userId(),
                membership.getRole(),
                request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(invoice);
    }
}
