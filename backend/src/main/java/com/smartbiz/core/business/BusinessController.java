package com.smartbiz.core.business;

import com.smartbiz.core.auth.RefreshTokenService;
import com.smartbiz.core.business.dto.AddMemberRequest;
import com.smartbiz.core.business.dto.BusinessDto;
import com.smartbiz.core.business.dto.BusinessMemberDto;
import com.smartbiz.core.business.dto.BusinessOnboardingResponse;
import com.smartbiz.core.business.dto.CreateBusinessRequest;
import com.smartbiz.core.business.dto.UpdateBusinessProfileRequest;
import com.smartbiz.core.business.dto.UpdateMemberRoleRequest;
import com.smartbiz.core.common.CookieUtils;
import com.smartbiz.core.security.SmartBizPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/businesses")
public class BusinessController {

    private final BusinessService businessService;
    private final RefreshTokenService refreshTokenService;

    public BusinessController(BusinessService businessService, RefreshTokenService refreshTokenService) {
        this.businessService = businessService;
        this.refreshTokenService = refreshTokenService;
    }

    @PostMapping
    public ResponseEntity<BusinessOnboardingResponse> createBusiness(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @Valid @RequestBody CreateBusinessRequest request,
            HttpServletRequest httpRequest
    ) {
        String rawRefreshToken = CookieUtils.extractCookieValue(httpRequest, refreshTokenService.getCookieName());
        BusinessOnboardingResponse response = businessService.createBusiness(
                principal.userId(),
                request,
                rawRefreshToken
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<BusinessDto>> listMyBusinesses(@AuthenticationPrincipal SmartBizPrincipal principal) {
        return ResponseEntity.ok(businessService.listUserBusinesses(principal.userId()));
    }

    @GetMapping("/{businessId}")
    public ResponseEntity<BusinessDto> getBusiness(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID businessId
    ) {
        return ResponseEntity.ok(businessService.getBusiness(principal.userId(), businessId));
    }

    @PutMapping("/{businessId}")
    public ResponseEntity<BusinessDto> updateBusinessProfile(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID businessId,
            @Valid @RequestBody UpdateBusinessProfileRequest request
    ) {
        return ResponseEntity.ok(businessService.updateBusinessProfile(principal.userId(), businessId, request));
    }

    @GetMapping("/{businessId}/members")
    public ResponseEntity<List<BusinessMemberDto>> listMembers(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID businessId
    ) {
        return ResponseEntity.ok(businessService.listMembers(principal.userId(), businessId));
    }

    @PostMapping("/{businessId}/members")
    public ResponseEntity<BusinessMemberDto> addMember(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID businessId,
            @Valid @RequestBody AddMemberRequest request
    ) {
        BusinessMemberDto created = businessService.addMember(principal.userId(), businessId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PatchMapping("/{businessId}/members/{membershipId}/role")
    public ResponseEntity<BusinessMemberDto> updateMemberRole(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @PathVariable UUID businessId,
            @PathVariable UUID membershipId,
            @Valid @RequestBody UpdateMemberRoleRequest request
    ) {
        return ResponseEntity.ok(
                businessService.updateMemberRole(principal.userId(), businessId, membershipId, request)
        );
    }
}
