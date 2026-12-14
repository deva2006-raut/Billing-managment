package com.smartbiz.core.product;

import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.domain.model.BusinessMembership;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.product.dto.CreateProductRequest;
import com.smartbiz.core.product.dto.ProductResponse;
import com.smartbiz.core.product.dto.UpdateProductRequest;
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
@RequestMapping("/api/v1/products")
public class ProductController {

    private final ProductService productService;
    private final BusinessAccessGuard businessAccessGuard;

    public ProductController(ProductService productService, BusinessAccessGuard businessAccessGuard) {
        this.productService = productService;
        this.businessAccessGuard = businessAccessGuard;
    }

    @GetMapping
    public ResponseEntity<PageResponse<ProductResponse>> listProducts(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) Boolean lowStockOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "name") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusiness(principal);
        boolean includeCost = membership.getRole() != Role.STAFF;
        return ResponseEntity.ok(productService.listProducts(
                membership.getBusiness().getId(),
                search,
                categoryId,
                active,
                lowStockOnly,
                page,
                size,
                sortBy,
                sortDir,
                includeCost
        ));
    }

    @PostMapping
    public ResponseEntity<ProductResponse> createProduct(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @Valid @RequestBody CreateProductRequest request
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusinessRole(
                principal, Role.OWNER, Role.ADMIN
        );
        ProductResponse created = productService.createProduct(
                membership.getBusiness().getId(),
                principal.userId(),
                request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProductResponse> getProduct(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusiness(principal);
        boolean includeCost = membership.getRole() != Role.STAFF;
        return ResponseEntity.ok(productService.getProduct(membership.getBusiness().getId(), id, includeCost));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProductResponse> updateProduct(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateProductRequest request
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusinessRole(
                principal, Role.OWNER, Role.ADMIN
        );
        return ResponseEntity.ok(productService.updateProduct(
                membership.getBusiness().getId(),
                id,
                request
        ));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ProductResponse> deactivateProduct(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusinessRole(
                principal, Role.OWNER, Role.ADMIN
        );
        return ResponseEntity.ok(productService.deactivateProduct(membership.getBusiness().getId(), id));
    }
}
