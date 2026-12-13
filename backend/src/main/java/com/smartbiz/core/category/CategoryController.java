package com.smartbiz.core.category;

import com.smartbiz.core.category.dto.CategoryResponse;
import com.smartbiz.core.category.dto.CreateCategoryRequest;
import com.smartbiz.core.category.dto.UpdateCategoryRequest;
import com.smartbiz.core.common.PageResponse;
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
@RequestMapping("/api/v1/categories")
public class CategoryController {

    private final CategoryService categoryService;
    private final BusinessAccessGuard businessAccessGuard;

    public CategoryController(CategoryService categoryService, BusinessAccessGuard businessAccessGuard) {
        this.categoryService = categoryService;
        this.businessAccessGuard = businessAccessGuard;
    }

    @GetMapping
    public ResponseEntity<PageResponse<CategoryResponse>> listCategories(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusiness(principal);
        return ResponseEntity.ok(
                categoryService.listCategories(membership.getBusiness().getId(), search, active, page, size)
        );
    }

    @PostMapping
    public ResponseEntity<CategoryResponse> createCategory(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @Valid @RequestBody CreateCategoryRequest request
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusinessRole(
                principal, Role.OWNER, Role.ADMIN
        );
        CategoryResponse created = categoryService.createCategory(membership.getBusiness().getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ResponseEntity<CategoryResponse> getCategory(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusiness(principal);
        return ResponseEntity.ok(categoryService.getCategory(membership.getBusiness().getId(), id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CategoryResponse> updateCategory(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateCategoryRequest request
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusinessRole(
                principal, Role.OWNER, Role.ADMIN
        );
        return ResponseEntity.ok(categoryService.updateCategory(membership.getBusiness().getId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<CategoryResponse> deactivateCategory(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID id
    ) {
        BusinessMembership membership = businessAccessGuard.requireActiveBusinessRole(
                principal, Role.OWNER, Role.ADMIN
        );
        return ResponseEntity.ok(categoryService.deactivateCategory(membership.getBusiness().getId(), id));
    }
}
