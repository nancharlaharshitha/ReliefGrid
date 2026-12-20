package com.reliefgrid.dto;

import com.reliefgrid.model.Enums;
import jakarta.validation.constraints.*;

public final class AuthDtos {
    private AuthDtos() {}

    public record RegisterRequest(
        @NotBlank @Size(min = 2, max = 120) String fullName,
        @NotBlank @Email @Size(max = 160) String email,
        @NotBlank @Size(min = 8, max = 100) String password,
        @NotNull Enums.Role role,
        @Size(max = 160) String organization
    ) {}

    public record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank String password
    ) {}

    public record UserResponse(
        Long id,
        String fullName,
        String email,
        Enums.Role role,
        String organization
    ) {}

    public record AuthResponse(
        String token,
        String tokenType,
        long expiresInSeconds,
        UserResponse user
    ) {}
}
