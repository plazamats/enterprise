package com.enterprise.iam.mapper;

import com.enterprise.iam.domain.Role;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.dto.AccessRequestDtos.UserSummary;
import com.enterprise.iam.dto.UserDtos.RoleSummary;
import com.enterprise.iam.dto.UserDtos.UserDto;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserDto toDto(User user, Boolean mfaEnabled) {
        Instant now = Instant.now();
        List<RoleSummary> roles = user.getRoles().stream()
                .sorted(Comparator.comparingInt(Role::getRankLevel).reversed().thenComparing(Role::getName))
                .map(r -> new RoleSummary(r.getId(), r.getName(), r.getRankLevel()))
                .toList();
        return new UserDto(user.getId(), user.getOrganization().getId(), user.getOrganization().getName(),
                user.getEmail(), user.getFirstName(), user.getLastName(), user.getFullName(), user.getStatus(),
                user.isEmailVerified(), user.isLocked(now), user.getLockedUntil(), user.getDepartment(),
                user.getJobTitle(), roles, mfaEnabled, user.getLastLoginAt(), user.getCreatedAt());
    }

    public UserSummary toSummary(User user) {
        return user == null ? null : new UserSummary(user.getId(), user.getFullName(), user.getEmail());
    }
}
