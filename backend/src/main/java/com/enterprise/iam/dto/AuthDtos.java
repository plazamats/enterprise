package com.enterprise.iam.dto;

import com.enterprise.iam.validation.StrongPassword;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }


    public record RegisterRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @StrongPassword String password,
            @NotBlank @Size(max = 80) String firstName,
            @NotBlank @Size(max = 80) String lastName,
            @NotBlank @Size(min = 2, max = 150) String organizationName) {
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 128) String password) {
    }

    public record MfaLoginRequest(
            @Size(max = 2000) String mfaToken,
            @NotBlank @Pattern(regexp = "\\d{6}", message = "Code must be 6 digits") String code) {
    }

    public record TokenRequest(@NotBlank @Size(max = 200) String token) {
    }

    public record EmailRequest(@NotBlank @Email @Size(max = 254) String email) {
    }

    public record ResetPasswordRequest(
            @NotBlank @Size(max = 200) String token,
            @NotBlank @StrongPassword String newPassword) {
    }

    public record ChangePasswordRequest(
            @NotBlank @Size(max = 128) String currentPassword,
            @NotBlank @StrongPassword String newPassword) {
    }


    public record LoginResponse(Boolean mfaRequired, String mfaToken, String accessToken, String tokenType,
                                Long expiresIn, Boolean mfaSetupRequired) {

        public static LoginResponse challenge(String mfaToken) {
            return new LoginResponse(true, mfaToken, null, null, null, null);
        }

        public static LoginResponse session(String accessToken, long expiresIn, boolean mfaSetupRequired) {
            return new LoginResponse(null, null, accessToken, "Bearer", expiresIn, mfaSetupRequired);
        }
    }

    public record SessionDto(UUID id, Instant createdAt, Instant expiresAt, String ipAddress,
                             String userAgent, boolean current) {
    }

    public record ProvidersResponse(boolean google) {
    }

    public record MessageResponse(String message) {
    }
}
