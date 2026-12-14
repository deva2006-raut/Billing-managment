package com.smartbiz.core.business;

import com.smartbiz.core.auth.AuthService;
import com.smartbiz.core.auth.dto.AuthResponse;
import com.smartbiz.core.business.dto.AddMemberRequest;
import com.smartbiz.core.business.dto.BusinessDto;
import com.smartbiz.core.business.dto.BusinessMemberDto;
import com.smartbiz.core.business.dto.BusinessOnboardingResponse;
import com.smartbiz.core.business.dto.CreateBusinessRequest;
import com.smartbiz.core.business.dto.UpdateBusinessProfileRequest;
import com.smartbiz.core.business.dto.UpdateMemberRoleRequest;
import com.smartbiz.core.common.ConflictException;
import com.smartbiz.core.common.ResourceNotFoundException;
import com.smartbiz.core.domain.model.Business;
import com.smartbiz.core.domain.model.BusinessMembership;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.domain.model.User;
import com.smartbiz.core.domain.repository.BusinessMembershipRepository;
import com.smartbiz.core.domain.repository.BusinessRepository;
import com.smartbiz.core.domain.repository.UserRepository;
import com.smartbiz.core.security.BusinessAccessGuard;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class BusinessService {

    private final BusinessRepository businessRepository;
    private final BusinessMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final BusinessAccessGuard accessGuard;
    private final AuthService authService;

    public BusinessService(
            BusinessRepository businessRepository,
            BusinessMembershipRepository membershipRepository,
            UserRepository userRepository,
            BusinessAccessGuard accessGuard,
            AuthService authService
    ) {
        this.businessRepository = businessRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
        this.accessGuard = accessGuard;
        this.authService = authService;
    }

    @Transactional
    public BusinessOnboardingResponse createBusiness(
            UUID userId,
            CreateBusinessRequest request,
            String rawRefreshToken
    ) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        Business business = new Business();
        business.setName(request.name().trim());
        business.setCurrencyCode(
                request.currencyCode() != null && !request.currencyCode().isBlank()
                        ? request.currencyCode().trim().toUpperCase(Locale.ROOT)
                        : "USD"
        );
        business.setTaxRatePercent(
                request.taxRatePercent() != null ? request.taxRatePercent() : BigDecimal.ZERO
        );
        business.setInvoicePrefix(
                request.invoicePrefix() != null && !request.invoicePrefix().isBlank()
                        ? request.invoicePrefix().trim().toUpperCase(Locale.ROOT)
                        : "INV"
        );
        business.setAddress(trimToNull(request.address()));
        business.setPhone(trimToNull(request.phone()));
        business.setEmail(trimToNull(request.email()));
        business.setGstin(normalizeUpper(request.gstin()));
        business.setStateCode(normalizeUpper(request.stateCode()));
        business.setActive(true);
        business = businessRepository.save(business);

        BusinessMembership membership = new BusinessMembership();
        membership.setUser(user);
        membership.setBusiness(business);
        membership.setRole(Role.OWNER);
        membership.setActive(true);
        membershipRepository.save(membership);

        AuthResponse auth = authService.issueAuthResponseForBusiness(user, business.getId(), Role.OWNER, rawRefreshToken);
        return new BusinessOnboardingResponse(toDto(business, Role.OWNER), auth);
    }

    @Transactional(readOnly = true)
    public List<BusinessDto> listUserBusinesses(UUID userId) {
        return membershipRepository.findAllByUserIdAndActiveTrueOrderByCreatedAtAsc(userId).stream()
                .filter(m -> m.getBusiness().isActive())
                .map(m -> toDto(m.getBusiness(), m.getRole()))
                .toList();
    }

    @Transactional(readOnly = true)
    public BusinessDto getBusiness(UUID userId, UUID businessId) {
        BusinessMembership membership = accessGuard.requireMembership(userId, businessId);
        return toDto(membership.getBusiness(), membership.getRole());
    }

    @Transactional(readOnly = true)
    public List<BusinessMemberDto> listMembers(UUID userId, UUID businessId) {
        accessGuard.requireMembership(userId, businessId);
        return membershipRepository.findAllByBusinessIdAndActiveTrueOrderByCreatedAtAsc(businessId).stream()
                .map(this::toMemberDto)
                .toList();
    }

    @Transactional
    public BusinessMemberDto addMember(UUID actorUserId, UUID businessId, AddMemberRequest request) {
        businessRepository.findByIdForUpdate(businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Business not found."));
        BusinessMembership actorMembership = accessGuard.requireRole(actorUserId, businessId, Role.OWNER, Role.ADMIN);
        if (request.role() == Role.OWNER && actorMembership.getRole() != Role.OWNER) {
            throw new AccessDeniedException("Only an OWNER can grant the OWNER role.");
        }

        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        User targetUser = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("No registered user found with email: " + normalizedEmail));

        if (!targetUser.isActive()) {
            throw new ConflictException("User account is inactive and cannot be added to a business.");
        }

        BusinessMembership existing = membershipRepository.findByUserIdAndBusinessId(targetUser.getId(), businessId)
                .orElse(null);
        if (existing != null) {
            if (existing.isActive()) {
                throw new ConflictException("User is already an active member of this business.");
            }
            existing.setRole(request.role());
            existing.setActive(true);
            return toMemberDto(membershipRepository.save(existing));
        }

        BusinessMembership membership = new BusinessMembership();
        membership.setUser(targetUser);
        membership.setBusiness(actorMembership.getBusiness());
        membership.setRole(request.role());
        membership.setActive(true);
        membership = membershipRepository.save(membership);
        return toMemberDto(membership);
    }

    @Transactional
    public BusinessMemberDto updateMemberRole(
            UUID actorUserId,
            UUID businessId,
            UUID membershipId,
            UpdateMemberRoleRequest request
    ) {
        businessRepository.findByIdForUpdate(businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Business not found."));
        accessGuard.requireRole(actorUserId, businessId, Role.OWNER);

        BusinessMembership target = membershipRepository.findByIdAndBusinessId(membershipId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Membership not found in this business."));

        if (!target.isActive()) {
            throw new ConflictException("Cannot update role of an inactive business membership.");
        }

        if (target.getRole() == Role.OWNER && request.role() != Role.OWNER) {
            long ownerCount = membershipRepository.findAllByBusinessIdAndActiveTrueOrderByCreatedAtAsc(businessId)
                    .stream()
                    .filter(m -> m.getRole() == Role.OWNER)
                    .count();
            if (ownerCount <= 1) {
                throw new ConflictException("Cannot demote the sole remaining OWNER of the business.");
            }
        }

        target.setRole(request.role());
        target = membershipRepository.save(target);
        return toMemberDto(target);
    }

    @Transactional
    public BusinessDto updateBusinessProfile(
            UUID actorUserId,
            UUID businessId,
            UpdateBusinessProfileRequest request
    ) {
        BusinessMembership membership = accessGuard.requireRole(actorUserId, businessId, Role.OWNER, Role.ADMIN);
        Business business = membership.getBusiness();
        business.setName(request.name().trim());
        if (request.taxRatePercent() != null) {
            business.setTaxRatePercent(request.taxRatePercent());
        }
        if (request.invoicePrefix() != null && !request.invoicePrefix().isBlank()) {
            business.setInvoicePrefix(request.invoicePrefix().trim().toUpperCase(Locale.ROOT));
        }
        business.setAddress(trimToNull(request.address()));
        business.setPhone(trimToNull(request.phone()));
        business.setEmail(trimToNull(request.email()));
        business.setGstin(normalizeUpper(request.gstin()));
        business.setStateCode(normalizeUpper(request.stateCode()));
        business = businessRepository.save(business);
        return toDto(business, membership.getRole());
    }

    private BusinessDto toDto(Business business, Role callerRole) {
        return new BusinessDto(
                business.getId(),
                business.getName(),
                business.getCurrencyCode(),
                business.getTaxRatePercent(),
                business.getInvoicePrefix(),
                business.getAddress(),
                business.getPhone(),
                business.getEmail(),
                business.getGstin(),
                business.getStateCode(),
                callerRole,
                business.getCreatedAt()
        );
    }

    private BusinessMemberDto toMemberDto(BusinessMembership m) {
        return new BusinessMemberDto(
                m.getId(),
                m.getUser().getId(),
                m.getUser().getFullName(),
                m.getUser().getEmail(),
                m.getRole(),
                m.isActive(),
                m.getCreatedAt()
        );
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeUpper(String value) {
        String trimmed = trimToNull(value);
        return trimmed != null ? trimmed.toUpperCase(Locale.ROOT) : null;
    }
}
