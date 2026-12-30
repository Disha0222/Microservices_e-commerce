package com.shopmesh.user.dto;

import com.shopmesh.user.validation.StrongPassword;
import com.shopmesh.user.validation.ValidEmailDomain;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 120, message = "Name must be between 2 and 120 characters")
        String name,

        @NotBlank(message = "Email is required")
        @ValidEmailDomain
        String email,

        @NotBlank(message = "Password is required")
        @StrongPassword
        String password
) {
}
