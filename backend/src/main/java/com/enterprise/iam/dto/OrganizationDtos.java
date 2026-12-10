package com.enterprise.iam.dto;

import com.enterprise.iam.domain.MemberType;
import com.enterprise.iam.domain.OrganizationStatus;
import com.enterprise.iam.domain.UserStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class OrganizationDtos {

    private OrganizationDtos() {
    }

    public record OrganizationDto(UUID id, String name, String slug, OrganizationStatus status, boolean platform,
                                  boolean mfaRequired, String allowedEmailDomain, Long memberCount, Instant createdAt) {
    }

    public record CreateOrganizationRequest(
            @NotBlank @Size(min = 2, max = 150) String name,
            @NotBlank @Email @Size(max = 254) String adminEmail,
            @NotBlank @Size(max = 80) String adminFirstName,
            @NotBlank @Size(max = 80) String adminLastName) {
    }


    public record UpdateOrganizationRequest(
            @Size(min = 2, max = 150) String name,
            Boolean mfaRequired,
            @Size(max = 255) @Pattern(regexp = "^$|^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$",
                    message = "Enter a domain such as example.com") String allowedEmailDomain) {
    }

    public record MemberDto(UUID userId, String email, String fullName, MemberType memberType,
                            UserStatus status, Instant joinedAt) {
    }
}
