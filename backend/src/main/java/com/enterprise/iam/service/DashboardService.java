package com.enterprise.iam.service;

import com.enterprise.iam.domain.AccessRequestStatus;
import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.AuditLog;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.domain.UserStatus;
import com.enterprise.iam.dto.DashboardDtos.DailyLogins;
import com.enterprise.iam.dto.DashboardDtos.DashboardResponse;
import com.enterprise.iam.dto.AuditDtos.AuditLogDto;
import com.enterprise.iam.repository.AccessRequestRepository;
import com.enterprise.iam.repository.AuditLogRepository;
import com.enterprise.iam.repository.AuditLogSpecifications;
import com.enterprise.iam.repository.LoginAttemptRepository;
import com.enterprise.iam.repository.OrganizationRepository;
import com.enterprise.iam.repository.UserRepository;
import com.enterprise.iam.repository.UserSpecifications;
import com.enterprise.iam.security.IamUserPrincipal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {

    private static final int DAYS = 14;

    private final UserRepository users;
    private final OrganizationRepository organizations;
    private final AccessRequestRepository accessRequests;
    private final LoginAttemptRepository loginAttempts;
    private final AuditLogRepository auditLogs;
    private final AuditQueryService auditQuery;

    public DashboardService(UserRepository users, OrganizationRepository organizations,
                            AccessRequestRepository accessRequests, LoginAttemptRepository loginAttempts,
                            AuditLogRepository auditLogs, AuditQueryService auditQuery) {
        this.users = users;
        this.organizations = organizations;
        this.accessRequests = accessRequests;
        this.loginAttempts = loginAttempts;
        this.auditLogs = auditLogs;
        this.auditQuery = auditQuery;
    }

    @Transactional(readOnly = true)
    public DashboardResponse overview(IamUserPrincipal actor) {
        boolean platform = actor.isSuperAdmin();
        Instant now = Instant.now();

        Specification<User> scope = UserSpecifications.notDeleted();
        if (!platform) {
            scope = scope.and(UserSpecifications.inOrganization(actor.getOrganizationId()));
        }
        long total = users.count(scope);
        long active = users.count(scope.and(UserSpecifications.hasStatus(UserStatus.ACTIVE))
                .and(UserSpecifications.unlocked(now)));
        long locked = users.count(scope.and(UserSpecifications.locked(now)));
        long orgCount = platform ? organizations.count() : 1;
        long pending = platform
                ? accessRequests.countByStatus(AccessRequestStatus.PENDING)
                : accessRequests.countByOrganizationIdAndStatus(actor.getOrganizationId(), AccessRequestStatus.PENDING);

        boolean canViewEvents = actor.hasPermission("AUDIT_READ");
        List<AuditLogDto> events = List.of();
        if (canViewEvents) {
            Specification<AuditLog> eventSpec = AuditLogSpecifications.actionIn(AuditAction.SECURITY_EVENTS);
            if (!platform) {
                eventSpec = eventSpec.and(AuditLogSpecifications.inOrganization(actor.getOrganizationId()));
            }
            events = auditQuery.toResponse(auditLogs.findAll(eventSpec,
                    PageRequest.of(0, 8, Sort.by(Sort.Direction.DESC, "createdAt")))).content();
        }
        return new DashboardResponse(platform ? "PLATFORM" : "ORGANIZATION", total, active, locked, orgCount, pending,
                loginActivity(actor, platform, now), events, canViewEvents);
    }

    private List<DailyLogins> loginActivity(IamUserPrincipal actor, boolean platform, Instant now) {
        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate first = today.minusDays(DAYS - 1);
        Instant since = first.atStartOfDay().toInstant(ZoneOffset.UTC);
        List<LoginAttemptRepository.DailyCount> rows = platform
                ? loginAttempts.dailyForPlatform(since)
                : loginAttempts.dailyForOrganization(since, actor.getOrganizationId());
        Map<String, long[]> byDay = new HashMap<>();
        for (LoginAttemptRepository.DailyCount row : rows) {
            long[] counts = byDay.computeIfAbsent(row.getDay(), d -> new long[2]);
            counts[row.getSuccess() ? 0 : 1] += row.getCnt();
        }
        List<DailyLogins> result = new ArrayList<>();
        for (int i = 0; i < DAYS; i++) {
            LocalDate day = first.plus(i, ChronoUnit.DAYS);
            long[] counts = byDay.getOrDefault(day.toString(), new long[2]);
            result.add(new DailyLogins(day.toString(), counts[0], counts[1]));
        }
        return result;
    }
}
