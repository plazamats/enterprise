package com.enterprise.iam.dto;

import java.util.List;

public final class DashboardDtos {

    private DashboardDtos() {
    }

    public record DailyLogins(String date, long successful, long failed) {
    }

    public record DashboardResponse(String scope, long totalUsers, long activeUsers, long lockedAccounts,
                                    long totalOrganizations, long pendingAccessRequests,
                                    List<DailyLogins> loginActivity, List<AuditDtos.AuditLogDto> recentSecurityEvents,
                                    boolean canViewSecurityEvents) {
    }
}
