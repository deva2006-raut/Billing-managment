package com.smartbiz.core.security;

import com.smartbiz.core.domain.model.BusinessMembership;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.domain.model.User;
import com.smartbiz.core.domain.repository.BusinessMembershipRepository;
import com.smartbiz.core.domain.repository.UserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Authenticates Bearer JWT tokens and validates active user and business membership state
 * against the database on every request.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final BusinessMembershipRepository membershipRepository;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserRepository userRepository,
            BusinessMembershipRepository membershipRepository
    ) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            SecurityContextHolder.clearContext();
            filterChain.doFilter(request, response);
            return;
        }

        try {
            JwtService.ParsedJwt parsed = jwtService.parseAndVerify(token);
            Optional<User> userOpt = userRepository.findById(parsed.userId());
            if (userOpt.isEmpty() || !userOpt.get().isActive()) {
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }

            User user = userOpt.get();
            UUID verifiedBusinessId = null;
            Role verifiedRole = null;

            if (parsed.activeBusinessId() != null) {
                Optional<BusinessMembership> membershipOpt = membershipRepository
                        .findByUserIdAndBusinessIdAndActiveTrue(user.getId(), parsed.activeBusinessId());
                if (membershipOpt.isPresent() && membershipOpt.get().getBusiness().isActive()) {
                    verifiedBusinessId = membershipOpt.get().getBusiness().getId();
                    verifiedRole = membershipOpt.get().getRole();
                }
            }

            SmartBizPrincipal principal = new SmartBizPrincipal(
                    user.getId(),
                    user.getEmail(),
                    user.getFullName(),
                    verifiedBusinessId,
                    verifiedRole
            );

            List<SimpleGrantedAuthority> authorities = verifiedRole != null
                    ? List.of(new SimpleGrantedAuthority("ROLE_" + verifiedRole.name()))
                    : List.of();

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(principal, null, authorities);
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Rejected invalid JWT on {}: {}", request.getRequestURI(), ex.getMessage());
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }
}
