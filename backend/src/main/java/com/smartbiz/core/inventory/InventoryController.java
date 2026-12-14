package com.smartbiz.core.inventory;

import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.domain.model.BusinessMembership;
import com.smartbiz.core.domain.model.InventoryTransactionType;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.inventory.dto.InventoryOverviewResponse;
import com.smartbiz.core.inventory.dto.InventoryTransactionResponse;
import com.smartbiz.core.inventory.dto.StockAdjustmentRequest;
import com.smartbiz.core.inventory.dto.StockMovementRequest;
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
@RequestMapping("/api/v1/inventory")
public class InventoryController {

    private final InventoryService inventoryService;
    private final BusinessAccessGuard businessAccessGuard;

    public InventoryController(InventoryService inventoryService, BusinessAccessGuard businessAccessGuard) {
        this.inventoryService = inventoryService;
        this.businessAccessGuard = businessAccessGuard;
    }

    @GetMapping
    public ResponseEntity<InventoryOverviewResponse> getOverview(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) Boolean lowStockOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "name") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusiness(principal);
        boolean includeCost = membership.getRole() != Role.STAFF;
        return ResponseEntity.ok(inventoryService.getInventoryOverview(
                membership.getBusiness().getId(),
                search,
                categoryId,
                lowStockOnly,
                page,
                size,
                sortBy,
                sortDir,
                includeCost
        ));
    }

    @GetMapping("/transactions")
    public ResponseEntity<PageResponse<InventoryTransactionResponse>> listTransactions(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) UUID productId,
            @RequestParam(required = false) InventoryTransactionType type,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusiness(principal);
        return ResponseEntity.ok(inventoryService.listTransactions(
                membership.getBusiness().getId(),
                productId,
                type,
                from,
                to,
                page,
                size
        ));
    }

    @PostMapping("/stock-in")
    public ResponseEntity<InventoryTransactionResponse> stockIn(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @Valid @RequestBody StockMovementRequest request
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusinessRole(
                principal, Role.OWNER, Role.ADMIN, Role.STAFF
        );
        InventoryTransactionResponse response = inventoryService.stockIn(
                membership.getBusiness().getId(),
                principal.userId(),
                request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/stock-out")
    public ResponseEntity<InventoryTransactionResponse> stockOut(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @Valid @RequestBody StockMovementRequest request
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusinessRole(
                principal, Role.OWNER, Role.ADMIN, Role.STAFF
        );
        InventoryTransactionResponse response = inventoryService.stockOut(
                membership.getBusiness().getId(),
                principal.userId(),
                request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/adjustments")
    public ResponseEntity<InventoryTransactionResponse> adjustStock(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @Valid @RequestBody StockAdjustmentRequest request
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusinessRole(
                principal, Role.OWNER, Role.ADMIN
        );
        InventoryTransactionResponse response = inventoryService.adjustStock(
                membership.getBusiness().getId(),
                principal.userId(),
                request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
