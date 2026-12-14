package com.smartbiz.core.expense;

import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.domain.model.BusinessMembership;
import com.smartbiz.core.domain.model.ExpenseStatus;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.expense.dto.CancelExpenseRequest;
import com.smartbiz.core.expense.dto.CreateExpenseRequest;
import com.smartbiz.core.expense.dto.ExpenseResponse;
import com.smartbiz.core.expense.dto.UpdateExpenseRequest;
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
@RequestMapping("/api/v1/expenses")
public class ExpenseController {

    private final ExpenseService expenseService;
    private final BusinessAccessGuard accessGuard;

    public ExpenseController(ExpenseService expenseService, BusinessAccessGuard accessGuard) {
        this.expenseService = expenseService;
        this.accessGuard = accessGuard;
    }

    @GetMapping
    public ResponseEntity<PageResponse<ExpenseResponse>> listExpenses(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) ExpenseStatus status,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        return ResponseEntity.ok(
                expenseService.listExpenses(
                        membership.getBusiness().getId(),
                        search,
                        category,
                        status,
                        from,
                        to,
                        page,
                        size
                )
        );
    }

    @PostMapping
    public ResponseEntity<ExpenseResponse> createExpense(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @Valid @RequestBody CreateExpenseRequest request
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        ExpenseResponse created = expenseService.createExpense(
                membership.getBusiness().getId(),
                principal.userId(),
                request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ExpenseResponse> getExpense(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusiness(principal);
        return ResponseEntity.ok(expenseService.getExpense(membership.getBusiness().getId(), id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ExpenseResponse> updateExpense(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateExpenseRequest request
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                expenseService.updateExpense(membership.getBusiness().getId(), id, request)
        );
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<ExpenseResponse> cancelExpense(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody CancelExpenseRequest request
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                expenseService.cancelExpense(
                        membership.getBusiness().getId(),
                        principal.userId(),
                        id,
                        request.reason()
                )
        );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ExpenseResponse> deactivateExpense(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id,
            @RequestParam(required = false) String reason
    ) {
        BusinessMembership membership = accessGuard.requireActiveBusinessRole(principal, Role.OWNER, Role.ADMIN);
        return ResponseEntity.ok(
                expenseService.cancelExpense(
                        membership.getBusiness().getId(),
                        principal.userId(),
                        id,
                        reason
                )
        );
    }
}
