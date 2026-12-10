package com.enterprise.iam.repository;

import com.enterprise.iam.domain.AccessRequest;
import com.enterprise.iam.domain.AccessRequestStatus;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

public final class AccessRequestSpecifications {

    private AccessRequestSpecifications() {
    }

    public static Specification<AccessRequest> inOrganization(UUID organizationId) {
        return (root, query, cb) -> cb.equal(root.get("organization").get("id"), organizationId);
    }

    public static Specification<AccessRequest> byRequester(UUID userId) {
        return (root, query, cb) -> cb.equal(root.get("requester").get("id"), userId);
    }

    public static Specification<AccessRequest> hasStatus(AccessRequestStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<AccessRequest> resourceMatches(String text) {
        String pattern = "%" + UserSpecifications.escapeLike(text.trim().toLowerCase(Locale.ROOT)) + "%";
        return (root, query, cb) -> cb.like(cb.lower(root.get("resourceName")), pattern, '\\');
    }
}
