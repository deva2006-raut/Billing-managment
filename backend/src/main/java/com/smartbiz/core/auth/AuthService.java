package com.smartbiz.core.auth;

import com.smartbiz.core.auth.dto.AuthResponse;
import com.smartbiz.core.auth.dto.LoginRequest;
import com.smartbiz.core.auth.dto.MembershipSummaryDto;
import com.smartbiz.core.auth.dto.RegisterRequest;
import com.smartbiz.core.auth.dto.UserProfileDto;
import com.smartbiz.core.common.ConflictException;
import com.smartbiz.core.common.ResourceNotFoundException;
import com.smartbiz.core.common.UnauthorizedException;
import com.smartbiz.core.domain.model.Business;
import com.smartbiz.core.domain.model.BusinessMembership;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.domain.model.User;
import com.smartbiz.core.domain.repository.BusinessMembershipRepository;
import com.smartbiz.core.domain.repository.BusinessRepository;
import com.smartbiz.core.domain.repository.UserRepository;
import com.smartbiz.core.security.BusinessAccessGuard;
import com.smartbiz.core.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final BusinessRepository businessRepository;
    private final BusinessMembershipRepository membershipRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final BusinessAccessGuard businessAccessGuard;

    public AuthService(
            UserRepository userRepository,
            BusinessRepository businessRepository,
            BusinessMembershipRepository membershipRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            BusinessAccessGuard businessAccessGuard
    ) {
        this.userRepository = userRepository;
        this.businessRepository = businessRepository;
        this.membershipRepository = membershipRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.businessAccessGuard = businessAccessGuard;
    }

    @Transactional
    public AuthSessionResult register(RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists.");
        }

        User user = new User();
        user.setFullName(request.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setActive(true);
        user.setLastLoginAt(Instant.now());
        user = userRepository.save(user);

        UUID activeBusinessId = null;
        Role activeRole = null;

        if (request.businessName() != null && !request.businessName().trim().isEmpty()) {
            Business business = new Business();
            business.setName(request.businessName().trim());
            business = businessRepository.save(business);

            BusinessMembership membership = new BusinessMembership();
            membership.setUser(user);
            membership.setBusiness(business);
            membership.setRole(Role.OWNER);
            membership.setActive(true);
            membershipRepository.save(membership);

            activeBusinessId = business.getId();
            activeRole = Role.OWNER;
        }

        String accessToken = jwtService.generateAccessToken(user, activeBusinessId, activeRole);
        RefreshTokenService.IssuedRefreshToken refresh =
                refreshTokenService.issueNewFamilyToken(user, activeBusinessId);

        UserProfileDto profile = buildUserProfile(user, activeBusinessId, activeRole);
        AuthResponse response = new AuthResponse(
                accessToken,
                "Bearer",
                jwtService.getAccessTokenExpirationSeconds(),
                profile
        );
        return new AuthSessionResult(response, refresh.rawToken());
    }

    @Transactional
    public AuthSessionResult login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password."));

        if (!user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid email or password.");
        }

        user.setLastLoginAt(Instant.now());
        user = userRepository.save(user);

        List<BusinessMembership> memberships = membershipRepository
                .findAllByUserIdAndActiveTrueOrderByCreatedAtAsc(user.getId())
                .stream()
                .filter(m -> m.getBusiness().isActive())
                .toList();

        UUID activeBusinessId = memberships.isEmpty() ? null : memberships.get(0).getBusiness().getId();
        Role activeRole = memberships.isEmpty() ? null : memberships.get(0).getRole();

        String accessToken = jwtService.generateAccessToken(user, activeBusinessId, activeRole);
        RefreshTokenService.IssuedRefreshToken refresh =
                refreshTokenService.issueNewFamilyToken(user, activeBusinessId);

        UserProfileDto profile = buildUserProfile(user, activeBusinessId, activeRole, memberships);
        AuthResponse response = new AuthResponse(
                accessToken,
                "Bearer",
                jwtService.getAccessTokenExpirationSeconds(),
                profile
        );
        return new AuthSessionResult(response, refresh.rawToken());
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthSessionResult refresh(String rawRefreshToken) {
        RefreshTokenService.RotatedRefreshToken rotated = refreshTokenService.rotateToken(rawRefreshToken);
        User user = rotated.user();

        List<BusinessMembership> memberships = membershipRepository
                .findAllByUserIdAndActiveTrueOrderByCreatedAtAsc(user.getId())
                .stream()
                .filter(m -> m.getBusiness().isActive())
                .toList();

        UUID resolvedBusinessId = null;
        Role resolvedRole = null;

        if (rotated.activeBusinessId() != null) {
            BusinessMembership match = memberships.stream()
                    .filter(m -> m.getBusiness().getId().equals(rotated.activeBusinessId()) && m.getBusiness().isActive())
                    .findFirst()
                    .orElse(null);
            if (match != null) {
                resolvedBusinessId = match.getBusiness().getId();
                resolvedRole = match.getRole();
            }
        }

        if (resolvedBusinessId == null && !memberships.isEmpty()) {
            resolvedBusinessId = memberships.get(0).getBusiness().getId();
            resolvedRole = memberships.get(0).getRole();
        }

        String accessToken = jwtService.generateAccessToken(user, resolvedBusinessId, resolvedRole);
        UserProfileDto profile = buildUserProfile(user, resolvedBusinessId, resolvedRole, memberships);
        AuthResponse response = new AuthResponse(
                accessToken,
                "Bearer",
                jwtService.getAccessTokenExpirationSeconds(),
                profile
        );
        return new AuthSessionResult(response, rotated.newRawToken());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenService.revokeByRawToken(rawRefreshToken);
    }

    @Transactional(readOnly = true)
    public UserProfileDto getCurrentProfile(UUID userId, UUID activeBusinessId, Role activeRole) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        return buildUserProfile(user, activeBusinessId, activeRole);
    }

    @Transactional
    public AuthResponse switchBusiness(UUID userId, UUID targetBusinessId, String rawRefreshToken) {
        BusinessMembership membership = businessAccessGuard.requireMembership(userId, targetBusinessId);
        User user = membership.getUser();
        refreshTokenService.updateActiveBusinessForCookie(rawRefreshToken, userId, targetBusinessId);

        String accessToken = jwtService.generateAccessToken(user, targetBusinessId, membership.getRole());
        UserProfileDto profile = buildUserProfile(user, targetBusinessId, membership.getRole());
        return new AuthResponse(
                accessToken,
                "Bearer",
                jwtService.getAccessTokenExpirationSeconds(),
                profile
        );
    }

    public AuthResponse issueAuthResponseForBusiness(User user, UUID businessId, Role role, String rawRefreshToken) {
        refreshTokenService.updateActiveBusinessForCookie(rawRefreshToken, user.getId(), businessId);
        String accessToken = jwtService.generateAccessToken(user, businessId, role);
        UserProfileDto profile = buildUserProfile(user, businessId, role);
        return new AuthResponse(
                accessToken,
                "Bearer",
                jwtService.getAccessTokenExpirationSeconds(),
                profile
        );
    }

    private UserProfileDto buildUserProfile(User user, UUID activeBusinessId, Role activeRole) {
        List<BusinessMembership> memberships = membershipRepository
                .findAllByUserIdAndActiveTrueOrderByCreatedAtAsc(user.getId());
        return buildUserProfile(user, activeBusinessId, activeRole, memberships);
    }

    private UserProfileDto buildUserProfile(
            User user,
            UUID activeBusinessId,
            Role activeRole,
            List<BusinessMembership> memberships
    ) {
        List<MembershipSummaryDto> summaries = memberships.stream()
                .filter(m -> m.getBusiness().isActive())
                .map(m -> new MembershipSummaryDto(
                        m.getId(),
                        m.getBusiness().getId(),
                        m.getBusiness().getName(),
                        m.getBusiness().getCurrencyCode(),
                        m.getRole(),
                        m.getCreatedAt()
                ))
                .toList();

        return new UserProfileDto(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                activeBusinessId,
                activeRole,
                summaries,
                user.getCreatedAt(),
                user.getLastLoginAt()
        );
    }

    public record AuthSessionResult(AuthResponse response, String rawRefreshToken) {
    }
}
