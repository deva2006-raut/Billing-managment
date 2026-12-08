package com.smartbiz.core.auth.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record SwitchBusinessRequest(
        @NotNull(message = "businessId is required")
        UUID businessId
) {
}
