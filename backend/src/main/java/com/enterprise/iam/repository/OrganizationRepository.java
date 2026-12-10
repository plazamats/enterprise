package com.enterprise.iam.repository;

import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.OrganizationStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {

    boolean existsBySlug(String slug);

    Optional<Organization> findByPlatformTrue();

    long countByStatus(OrganizationStatus status);
}
