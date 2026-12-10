package com.enterprise.iam.repository;

import com.enterprise.iam.domain.User;
import com.enterprise.iam.domain.UserStatus;
import jakarta.persistence.criteria.JoinType;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

public final class UserSpecifications {

    private UserSpecifications() {
    }

    public static Specification<User> notDeleted() {
        return (root, query, cb) -> cb.notEqual(root.get("status"), UserStatus.DELETED);
    }

    public static Specification<User> inOrganization(UUID organizationId) {
        return (root, query, cb) -> cb.equal(root.get("organization").get("id"), organizationId);
    }

    public static Specification<User> hasStatus(UserStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<User> hasRole(UUID roleId) {
        return (root, query, cb) -> cb.equal(root.join("roles", JoinType.INNER).get("id"), roleId);
    }

    public static Specification<User> locked(Instant now) {
        return (root, query, cb) -> cb.or(cb.isTrue(root.get("adminLocked")),
                cb.greaterThan(root.<Instant>get("lockedUntil"), now));
    }

    public static Specification<User> unlocked(Instant now) {
        return (root, query, cb) -> cb.and(cb.isFalse(root.get("adminLocked")),
                cb.or(cb.isNull(root.get("lockedUntil")), cb.lessThanOrEqualTo(root.<Instant>get("lockedUntil"), now)));
    }


    public static Specification<User> matches(String text) {
        String pattern = "%" + escapeLike(text.trim().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("email")), pattern, '\\'),
                cb.like(cb.lower(root.get("firstName")), pattern, '\\'),
                cb.like(cb.lower(root.get("lastName")), pattern, '\\'));
    }

    static String escapeLike(String input) {
        return input.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
