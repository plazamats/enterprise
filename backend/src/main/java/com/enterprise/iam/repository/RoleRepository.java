package com.enterprise.iam.repository;

import com.enterprise.iam.domain.Role;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoleRepository extends JpaRepository<Role, UUID> {

    @Query("""
            select distinct r from Role r left join fetch r.permissions
            where r.organization is null or r.organization.id = :orgId
            order by r.rankLevel desc, r.name
            """)
    List<Role> findVisibleToOrganization(@Param("orgId") UUID organizationId);

    @Query("select distinct r from Role r left join fetch r.permissions where r.id in :ids")
    List<Role> findAllWithPermissions(@Param("ids") Collection<UUID> ids);

    @Query("select r from Role r left join fetch r.permissions where r.organization is null and r.name = :name")
    Optional<Role> findSystemRole(@Param("name") String name);

    @Query("select count(r) > 0 from Role r where r.name = :name and (r.organization is null or r.organization.id = :orgId)")
    boolean existsVisibleName(@Param("name") String name, @Param("orgId") UUID orgId);

    @Query("select count(u) > 0 from User u join u.roles r where r.id = :roleId")
    boolean isAssigned(@Param("roleId") UUID roleId);
}
