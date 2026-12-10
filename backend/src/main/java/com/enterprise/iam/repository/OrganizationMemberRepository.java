package com.enterprise.iam.repository;

import com.enterprise.iam.domain.OrganizationMember;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, UUID> {

    Optional<OrganizationMember> findByUserId(UUID userId);

    @EntityGraph(attributePaths = "user")
    Page<OrganizationMember> findByOrganizationId(UUID organizationId, Pageable pageable);

    long countByOrganizationId(UUID organizationId);

    @Query("select m.user.id from OrganizationMember m where m.organization.id = :orgId")
    List<UUID> findUserIds(@Param("orgId") UUID organizationId);
}
