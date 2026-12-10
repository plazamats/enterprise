package com.enterprise.iam.repository;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.AuditLog;
import com.enterprise.iam.domain.AuditOutcome;
import java.time.Instant;
import java.util.Collection;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

public final class AuditLogSpecifications {

    private AuditLogSpecifications() {
    }

    public static Specification<AuditLog> inOrganization(UUID organizationId) {
        return (root, query, cb) -> cb.equal(root.get("organizationId"), organizationId);
    }

    public static Specification<AuditLog> hasAction(AuditAction action) {
        return (root, query, cb) -> cb.equal(root.get("action"), action);
    }

    public static Specification<AuditLog> actionIn(Collection<AuditAction> actions) {
        return (root, query, cb) -> root.get("action").in(actions);
    }

    public static Specification<AuditLog> hasOutcome(AuditOutcome outcome) {
        return (root, query, cb) -> cb.equal(root.get("outcome"), outcome);
    }

    public static Specification<AuditLog> byActor(UUID actorUserId) {
        return (root, query, cb) -> cb.equal(root.get("actorUserId"), actorUserId);
    }

    public static Specification<AuditLog> aboutUser(UUID userId) {
        return (root, query, cb) -> cb.or(cb.equal(root.get("actorUserId"), userId),
                cb.equal(root.get("entityId"), userId.toString()));
    }

    public static Specification<AuditLog> from(Instant from) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"), from);
    }

    public static Specification<AuditLog> until(Instant until) {
        return (root, query, cb) -> cb.lessThan(root.<Instant>get("createdAt"), until);
    }
}
