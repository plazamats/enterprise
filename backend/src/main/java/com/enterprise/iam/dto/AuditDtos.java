package com.enterprise.iam.dto;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.AuditOutcome;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class AuditDtos {

    private AuditDtos() {
    }

    public record AuditLogDto(UUID id, UUID organizationId, UUID actorUserId, String actorEmail, AuditAction action,
                              AuditOutcome outcome, String entityType, String entityId, String ipAddress,
                              Map<String, Object> metadata, Instant createdAt) {
    }
}
