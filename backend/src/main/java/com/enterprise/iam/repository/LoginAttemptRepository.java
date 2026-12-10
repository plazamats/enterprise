package com.enterprise.iam.repository;

import com.enterprise.iam.domain.LoginAttempt;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoginAttemptRepository extends JpaRepository<LoginAttempt, Long> {


    interface DailyCount {
        String getDay();

        boolean getSuccess();

        long getCnt();
    }

    @Query(value = """
            select to_char(created_at at time zone 'UTC', 'YYYY-MM-DD') as day, success as success, count(*) as cnt
            from login_attempts
            where created_at >= :since and organization_id = :orgId
            group by 1, 2
            order by 1
            """, nativeQuery = true)
    List<DailyCount> dailyForOrganization(@Param("since") Instant since, @Param("orgId") UUID organizationId);

    @Query(value = """
            select to_char(created_at at time zone 'UTC', 'YYYY-MM-DD') as day, success as success, count(*) as cnt
            from login_attempts
            where created_at >= :since
            group by 1, 2
            order by 1
            """, nativeQuery = true)
    List<DailyCount> dailyForPlatform(@Param("since") Instant since);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from LoginAttempt a where a.createdAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
