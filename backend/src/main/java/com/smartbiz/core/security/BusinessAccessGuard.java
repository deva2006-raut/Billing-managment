package com.smartbiz.core.security;

import com.smartbiz.core.domain.model.BusinessMembership;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.domain.repository.BusinessMembershipRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.UUID;

/**
 * Enforces strict multi-business tenant isolation and business-scoped RBAC.
 * Never trusts a client-supplied business_id without verifying an active membership.
 */
@Component
public class BusinessAccessGuard {

    private final BusinessMembershipRepository membershipRepository;

    public BusinessAccessGuard(BusinessMembershipRepository membershipRepository) {
        this.membershipRepository = membershipRepository;
    }

    public BusinessMembership requireActiveBusiness(SmartBizPrincipal principal) {
        if (principal == null || principal.activeBusinessId() == null) {
            throw new AccessDeniedException("An active business workspace is required.");
        }
        return requireMembership(principal.userId(), principal.activeBusinessId());
    }

    public BusinessMembership requireActiveBusinessRole(SmartBizPrincipal principal, Role... allowedRoles) {
        if (principal == null || principal.activeBusinessId() == null) {
            throw new AccessDeniedException("An active business workspace is required.");
        }
        return requireRole(principal.userId(), principal.activeBusinessId(), allowedRoles);
    }

    public BusinessMembership requireMembership(UUID userId, UUID businessId) {
        if (userId == null || businessId == null) {
            throw new AccessDeniedException("Business access denied.");
        }
        BusinessMembership membership = membershipRepository
                .findByUserIdAndBusinessIdAndActiveTrue(userId, businessId)
                .orElseThrow(() -> new AccessDeniedException("You do not have access to this business."));

        if (!membership.getBusiness().isActive()) {
            throw new AccessDeniedException("This business workspace is inactive.");
        }
        return membership;
    }

    public BusinessMembership requireRole(UUID userId, UUID businessId, Role... allowedRoles) {
        BusinessMembership membership = requireMembership(userId, businessId);
        boolean permitted = Arrays.asList(allowedRoles).contains(membership.getRole());
        if (!permitted) {
            throw new AccessDeniedException("Insufficient business role permissions for this operation.");
        }
        return membership;
    }
}
