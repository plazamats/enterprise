package com.enterprise.iam.repository;

import com.enterprise.iam.domain.AccessRequestEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccessRequestEventRepository extends JpaRepository<AccessRequestEvent, UUID> {

    @EntityGraph(attributePaths = "author")
    List<AccessRequestEvent> findByAccessRequestIdOrderByCreatedAtAsc(UUID accessRequestId);
}
