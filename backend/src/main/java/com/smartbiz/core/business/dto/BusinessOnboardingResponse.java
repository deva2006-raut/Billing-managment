package com.smartbiz.core.business.dto;

import com.smartbiz.core.auth.dto.AuthResponse;

public record BusinessOnboardingResponse(
        BusinessDto business,
        AuthResponse auth
) {
}
