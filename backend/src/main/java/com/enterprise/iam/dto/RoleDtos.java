package com.enterprise.iam.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public final class RoleDtos {

    private RoleDtos() {
    }

    public record RoleDto(UUID id, UUID organizationId, String name, String description, int rank, boolean system,
                          List<String> permissions, boolean assignable) {
    }

    public record PermissionDto(String code, String description, String category) {
    }

    public record CreateRoleRequest(
            @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{2,49}$",
                    message = "Use 3 to 50 uppercase letters, digits or underscores, starting with a letter") String name,
            @Size(max = 255) String description,
            @Min(1) @Max(99) int rank,
            @NotNull @Size(max = 50) List<@NotBlank @Size(max = 60) String> permissionCodes) {
    }

    public record UpdateRoleRequest(
            @Size(max = 255) String description,
            @Min(1) @Max(99) Integer rank,
            @Size(max = 50) List<@NotBlank @Size(max = 60) String> permissionCodes) {
    }
}
