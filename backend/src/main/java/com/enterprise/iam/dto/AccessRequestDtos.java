package com.enterprise.iam.dto;

import com.enterprise.iam.domain.AccessLevel;
import com.enterprise.iam.domain.AccessRequestEventType;
import com.enterprise.iam.domain.AccessRequestStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AccessRequestDtos {

    private AccessRequestDtos() {
    }

    public record UserSummary(UUID id, String name, String email) {
    }

    public record CreateRequest(
            @NotBlank @Size(max = 150) String resourceName,
            @NotNull AccessLevel accessLevel,
            @NotBlank @Size(min = 10, max = 2000) String justification) {
    }

    public record DecisionRequest(@Size(max = 1000) String comment) {
    }

    public record CommentRequest(@NotBlank @Size(max = 1000) String body) {
    }

    public record EventDto(UUID id, AccessRequestEventType type, UserSummary author, String body, Instant createdAt) {
    }

    public record AccessRequestDto(UUID id, UUID organizationId, UserSummary requester, UserSummary reviewer,
                                   String resourceName, AccessLevel accessLevel, String justification,
                                   AccessRequestStatus status, String decisionComment, Instant reviewedAt,
                                   Instant createdAt, List<EventDto> history) {
    }
}
