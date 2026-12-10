package com.enterprise.iam.repository;

import com.enterprise.iam.domain.AccessRequest;
import com.enterprise.iam.domain.AccessRequestStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AccessRequestRepository extends JpaRepository<AccessRequest, UUID>,
        JpaSpecificationExecutor<AccessRequest> {

    @EntityGraph(attributePaths = {"requester", "reviewer"})
    Optional<AccessRequest> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Override
    @EntityGraph(attributePaths = {"requester", "reviewer"})
    Page<AccessRequest> findAll(Specification<AccessRequest> spec, Pageable pageable);

    long countByOrganizationIdAndStatus(UUID organizationId, AccessRequestStatus status);

    long countByStatus(AccessRequestStatus status);
}
