package com.smartbiz.core.business.dto;

import com.smartbiz.core.domain.model.Role;
import jakarta.validation.constraints.NotNull;

public record UpdateMemberRoleRequest(
        @NotNull(message = "Role is required")
        Role role
) {
}
