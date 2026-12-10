package com.enterprise.iam.repository;

import com.enterprise.iam.domain.Permission;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PermissionRepository extends JpaRepository<Permission, UUID> {

    List<Permission> findAllByOrderByCategoryAscCodeAsc();

    List<Permission> findByCodeIn(Collection<String> codes);
}
