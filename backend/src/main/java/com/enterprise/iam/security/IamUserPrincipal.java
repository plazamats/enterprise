package com.enterprise.iam.security;

import com.enterprise.iam.domain.Permission;
import com.enterprise.iam.domain.Role;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.domain.UserStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;





public final class IamUserPrincipal implements UserDetails {

    private static final long serialVersionUID = 1L;
    public static final String SUPER_ADMIN = "SUPER_ADMIN";

    private final UUID userId;
    private final UUID organizationId;
    private final String email;
    private final boolean platformOrganization;
    private final Set<String> roleNames;
    private final Set<String> permissions;
    private final int maxRank;
    private final boolean enabled;
    private final boolean notLocked;
    private final boolean mfaEnrollmentPending;
    private final UUID sessionId;
    private final String tokenId;
    private final Set<GrantedAuthority> authorities;

    private IamUserPrincipal(User user, UUID sessionId, String tokenId, boolean mfaEnabled) {
        this.userId = user.getId();
        this.organizationId = user.getOrganization().getId();
        this.email = user.getEmail();
        this.platformOrganization = user.getOrganization().isPlatform();
        this.roleNames = user.getRoles().stream().map(Role::getName).collect(Collectors.toUnmodifiableSet());
        Set<String> perms = new HashSet<>();
        for (Role role : user.getRoles()) {
            for (Permission permission : role.getPermissions()) {
                perms.add(permission.getCode());
            }
        }
        this.permissions = Set.copyOf(perms);
        this.maxRank = user.maxRank();
        this.enabled = user.getStatus() == UserStatus.ACTIVE && user.getOrganization().isActive();
        this.notLocked = !user.isLocked(Instant.now());
        this.mfaEnrollmentPending = user.getOrganization().isMfaRequired() && !mfaEnabled;
        this.sessionId = sessionId;
        this.tokenId = tokenId;
        Set<GrantedAuthority> granted = new HashSet<>();
        roleNames.forEach(name -> granted.add(new SimpleGrantedAuthority("ROLE_" + name)));
        permissions.forEach(code -> granted.add(new SimpleGrantedAuthority(code)));
        this.authorities = Set.copyOf(granted);
    }

    public static IamUserPrincipal from(User user, UUID sessionId, String tokenId, boolean mfaEnabled) {
        return new IamUserPrincipal(user, sessionId, tokenId, mfaEnabled);
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getEmail() {
        return email;
    }

    public Set<String> getRoleNames() {
        return roleNames;
    }

    public Set<String> getPermissions() {
        return permissions;
    }

    public int getMaxRank() {
        return maxRank;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public String getTokenId() {
        return tokenId;
    }

    public boolean isMfaEnrollmentPending() {
        return mfaEnrollmentPending;
    }

    public boolean hasPermission(String code) {
        return permissions.contains(code);
    }

    public boolean hasRole(String name) {
        return roleNames.contains(name);
    }


    public boolean isSuperAdmin() {
        return platformOrganization && roleNames.contains(SUPER_ADMIN);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return null;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return notLocked;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }
}
