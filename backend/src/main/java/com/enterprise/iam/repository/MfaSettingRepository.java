package com.enterprise.iam.repository;

import com.enterprise.iam.domain.MfaSetting;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MfaSettingRepository extends JpaRepository<MfaSetting, UUID> {

    Optional<MfaSetting> findByUserId(UUID userId);

    boolean existsByUserIdAndEnabledTrue(UUID userId);

    void deleteByUserId(UUID userId);
}
