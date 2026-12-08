package com.smartbiz.core.auth;

import com.smartbiz.core.auth.dto.AuthResponse;
import com.smartbiz.core.auth.dto.LoginRequest;
import com.smartbiz.core.auth.dto.RegisterRequest;
import com.smartbiz.core.auth.dto.SwitchBusinessRequest;
import com.smartbiz.core.auth.dto.UserProfileDto;
import com.smartbiz.core.common.CookieUtils;
import com.smartbiz.core.common.UnauthorizedException;
import com.smartbiz.core.security.SmartBizPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;

    public AuthController(AuthService authService, RefreshTokenService refreshTokenService) {
        this.authService = authService;
        this.refreshTokenService = refreshTokenService;
    }

    @GetMapping("/csrf")
    public ResponseEntity<Map<String, String>> getCsrfToken(CsrfToken csrfToken) {
        return ResponseEntity.ok(Map.of(
                "token", csrfToken.getToken(),
                "headerName", csrfToken.getHeaderName()
        ));
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        AuthService.AuthSessionResult result = authService.register(request);
        ResponseCookie cookie = refreshTokenService.buildRefreshCookie(result.rawRefreshToken());
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(result.response());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthService.AuthSessionResult result = authService.login(request);
        ResponseCookie cookie = refreshTokenService.buildRefreshCookie(result.rawRefreshToken());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(result.response());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(HttpServletRequest request) {
        String rawRefreshToken = extractRefreshCookie(request);
        try {
            AuthService.AuthSessionResult result = authService.refresh(rawRefreshToken);
            ResponseCookie cookie = refreshTokenService.buildRefreshCookie(result.rawRefreshToken());
            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, cookie.toString())
                    .body(result.response());
        } catch (UnauthorizedException ex) {
            ResponseCookie cleared = refreshTokenService.clearRefreshCookie();
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.SET_COOKIE, cleared.toString())
                    .build();
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        String rawRefreshToken = extractRefreshCookie(request);
        authService.logout(rawRefreshToken);
        ResponseCookie cleared = refreshTokenService.clearRefreshCookie();
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cleared.toString())
                .build();
    }

    @GetMapping("/me")
    public ResponseEntity<UserProfileDto> me(@AuthenticationPrincipal SmartBizPrincipal principal) {
        UserProfileDto profile = authService.getCurrentProfile(
                principal.userId(),
                principal.activeBusinessId(),
                principal.activeRole()
        );
        return ResponseEntity.ok(profile);
    }

    @PostMapping("/switch-business")
    public ResponseEntity<AuthResponse> switchBusiness(
            @AuthenticationPrincipal SmartBizPrincipal principal,
            @Valid @RequestBody SwitchBusinessRequest request,
            HttpServletRequest httpRequest
    ) {
        String rawRefreshToken = extractRefreshCookie(httpRequest);
        AuthResponse response = authService.switchBusiness(
                principal.userId(),
                request.businessId(),
                rawRefreshToken
        );
        return ResponseEntity.ok(response);
    }

    private String extractRefreshCookie(HttpServletRequest request) {
        return CookieUtils.extractCookieValue(request, refreshTokenService.getCookieName());
    }
}
