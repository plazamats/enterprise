package com.enterprise.iam.dto;

import com.enterprise.iam.domain.UserStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class UserDtos {

    private UserDtos() {
    }

    public record RoleSummary(UUID id, String name, int rank) {
    }

    public record UserDto(UUID id, UUID organizationId, String organizationName, String email, String firstName,
                          String lastName, String fullName, UserStatus status, boolean emailVerified, boolean locked,
                          Instant lockedUntil, String department, String jobTitle, List<RoleSummary> roles,
                          Boolean mfaEnabled, Instant lastLoginAt, Instant createdAt) {
    }

    public record CreateUserRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 80) String firstName,
            @NotBlank @Size(max = 80) String lastName,
            @Size(max = 100) String department,
            @Size(max = 100) String jobTitle,
            @Size(max = 10) List<UUID> roleIds) {
    }


    public record UpdateUserRequest(
            @Size(min = 1, max = 80) String firstName,
            @Size(min = 1, max = 80) String lastName,
            @Size(max = 100) String department,
            @Size(max = 100) String jobTitle) {
    }

    public record UpdateRolesRequest(@NotEmpty @Size(max = 10) List<UUID> roleIds) {
    }

    public record UpdateProfileRequest(
            @NotBlank @Size(max = 80) String firstName,
            @NotBlank @Size(max = 80) String lastName) {
    }

    public record MeResponse(UserDto user, List<String> permissions, boolean mfaSetupRequired,
                             OrganizationDtos.OrganizationDto organization) {
    }
}
