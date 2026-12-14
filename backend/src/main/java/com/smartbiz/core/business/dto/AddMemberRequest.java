package com.smartbiz.core.business.dto;

import com.smartbiz.core.domain.model.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AddMemberRequest(
        @NotBlank(message = "User email is required")
        @Email(message = "Invalid email address")
        String email,

        @NotNull(message = "Role is required")
        Role role
) {
}
