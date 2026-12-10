package com.enterprise.iam.service;

import com.enterprise.iam.config.AppProperties;
import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.AuditOutcome;
import com.enterprise.iam.domain.MemberType;
import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.OrganizationMember;
import com.enterprise.iam.domain.RefreshToken;
import com.enterprise.iam.domain.Role;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.domain.UserStatus;
import com.enterprise.iam.dto.PageResponse;
import com.enterprise.iam.dto.UserDtos.CreateUserRequest;
import com.enterprise.iam.dto.UserDtos.MeResponse;
import com.enterprise.iam.dto.UserDtos.UpdateProfileRequest;
import com.enterprise.iam.dto.UserDtos.UpdateRolesRequest;
import com.enterprise.iam.dto.UserDtos.UpdateUserRequest;
import com.enterprise.iam.dto.UserDtos.UserDto;
import com.enterprise.iam.exception.ApiException;
import com.enterprise.iam.mapper.OrganizationMapper;
import com.enterprise.iam.mapper.UserMapper;
import com.enterprise.iam.repository.MfaSettingRepository;
import com.enterprise.iam.repository.OrganizationMemberRepository;
import com.enterprise.iam.repository.OrganizationRepository;
import com.enterprise.iam.repository.RoleRepository;
import com.enterprise.iam.repository.UserRepository;
import com.enterprise.iam.repository.UserSpecifications;
import com.enterprise.iam.security.AccessPolicy;
import com.enterprise.iam.security.IamUserPrincipal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class UserService {

    public record SearchCriteria(String q, UserStatus status, UUID roleId, Boolean locked, UUID organizationId) {
    }

    private final UserRepository users;
    private final OrganizationRepository organizations;
    private final OrganizationMemberRepository members;
    private final RoleRepository roles;
    private final MfaSettingRepository mfaSettings;
    private final MfaService mfaService;
    private final AccessPolicy policy;
    private final AuditService audit;
    private final RefreshTokenService refreshTokens;
    private final OneTimeTokenService tokenService;
    private final NotificationService notifications;
    private final UserMapper mapper;
    private final OrganizationMapper organizationMapper;
    private final AppProperties properties;

    public UserService(UserRepository users, OrganizationRepository organizations,
                       OrganizationMemberRepository members, RoleRepository roles,
                       MfaSettingRepository mfaSettings, MfaService mfaService, AccessPolicy policy,
                       AuditService audit, RefreshTokenService refreshTokens, OneTimeTokenService tokenService,
                       NotificationService notifications, UserMapper mapper, OrganizationMapper organizationMapper,
                       AppProperties properties) {
        this.users = users;
        this.organizations = organizations;
        this.members = members;
        this.roles = roles;
        this.mfaSettings = mfaSettings;
        this.mfaService = mfaService;
        this.policy = policy;
        this.audit = audit;
        this.refreshTokens = refreshTokens;
        this.tokenService = tokenService;
        this.notifications = notifications;
        this.mapper = mapper;
        this.organizationMapper = organizationMapper;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserDto> search(IamUserPrincipal actor, SearchCriteria criteria, Pageable pageable) {
        Specification<User> spec = UserSpecifications.notDeleted();
        if (!actor.isSuperAdmin()) {
            spec = spec.and(UserSpecifications.inOrganization(actor.getOrganizationId()));
        } else if (criteria.organizationId() != null) {
            spec = spec.and(UserSpecifications.inOrganization(criteria.organizationId()));
        }
        if (criteria.q() != null && !criteria.q().isBlank()) {
            spec = spec.and(UserSpecifications.matches(criteria.q()));
        }
        if (criteria.status() != null) {
            spec = spec.and(UserSpecifications.hasStatus(criteria.status()));
        }
        if (criteria.roleId() != null) {
            spec = spec.and(UserSpecifications.hasRole(criteria.roleId()));
        }
        if (criteria.locked() != null) {
            Instant now = Instant.now();
            spec = spec.and(criteria.locked() ? UserSpecifications.locked(now) : UserSpecifications.unlocked(now));
        }
        Page<User> page = users.findAll(spec, pageable);
        return PageResponse.of(page, user -> mapper.toDto(user, null));
    }

    @Transactional(readOnly = true)
    public UserDto get(IamUserPrincipal actor, UUID id) {
        User user = loadVisible(actor, id);
        return mapper.toDto(user, mfaSettings.existsByUserIdAndEnabledTrue(id));
    }

    @Transactional
    public UserDto create(IamUserPrincipal actor, CreateUserRequest request) {
        Organization organization = organizations.findById(actor.getOrganizationId())
                .orElseThrow(() -> ApiException.notFound("Organization not found"));
        String email = AuthService.normalizeEmail(request.email());
        requireAllowedDomain(organization, email);
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "A user with this email already exists");
        }
        Set<Role> assigned = new HashSet<>();
        if (request.roleIds() == null || request.roleIds().isEmpty()) {
            assigned.add(roles.findSystemRole("EMPLOYEE")
                    .orElseThrow(() -> new IllegalStateException("System role EMPLOYEE is missing")));
        } else {
            assigned.addAll(resolveRoles(actor, organization, request.roleIds()));
        }
        User user = new User(organization, email, request.firstName().trim(), request.lastName().trim());
        user.setDepartment(blankToNull(request.department()));
        user.setJobTitle(blankToNull(request.jobTitle()));
        user.setStatus(UserStatus.PENDING_VERIFICATION);
        user.setCreatedBy(actor.getUserId());
        user.setRoles(assigned);
        users.save(user);
        boolean admin = assigned.stream().anyMatch(r -> r.getName().equals("ADMIN"));
        members.save(new OrganizationMember(organization, user, admin ? MemberType.ADMIN : MemberType.MEMBER));

        String token = tokenService.createPasswordReset(user, properties.tokens().inviteTtl());
        notifications.sendInviteEmail(user.getEmail(), user.getFirstName(), organization.getName(), token);
        audit.success(AuditAction.USER_CREATED, actor, "USER", user.getId(),
                Map.of("roles", roleNames(assigned)));
        return mapper.toDto(user, false);
    }

    @Transactional
    public UserDto update(IamUserPrincipal actor, UUID id, UpdateUserRequest request) {
        User user = loadVisible(actor, id);
        policy.requireCanManage(actor, user);
        List<String> changed = new ArrayList<>();
        if (request.firstName() != null && !request.firstName().isBlank()) {
            user.setFirstName(request.firstName().trim());
            changed.add("firstName");
        }
        if (request.lastName() != null && !request.lastName().isBlank()) {
            user.setLastName(request.lastName().trim());
            changed.add("lastName");
        }
        if (request.department() != null) {
            user.setDepartment(blankToNull(request.department()));
            changed.add("department");
        }
        if (request.jobTitle() != null) {
            user.setJobTitle(blankToNull(request.jobTitle()));
            changed.add("jobTitle");
        }
        audit.success(AuditAction.USER_UPDATED, actor, "USER", id, Map.of("fields", String.join(",", changed)));
        return mapper.toDto(user, mfaSettings.existsByUserIdAndEnabledTrue(id));
    }

    @Transactional
    public UserDto updateRoles(IamUserPrincipal actor, UUID id, UpdateRolesRequest request) {
        User user = loadVisible(actor, id);
        requireNotSelf(actor, user, "change your own roles");
        policy.requireCanManage(actor, user);
        Organization organization = user.getOrganization();

        Set<Role> requested = new HashSet<>(resolveRoles(actor, organization, request.roleIds()));
        Set<Role> current = new HashSet<>(user.getRoles());
        Set<Role> added = new HashSet<>(requested);
        added.removeAll(current);
        Set<Role> removed = new HashSet<>(current);
        removed.removeAll(requested);
        for (Role role : removed) {
            policy.requireCanAssign(actor, organization, role);
        }
        user.setRoles(requested);

        boolean admin = requested.stream().anyMatch(r -> r.getName().equals("ADMIN"));
        members.findByUserId(id).ifPresent(m -> {
            if (m.getMemberType() != MemberType.OWNER) {
                m.setMemberType(admin ? MemberType.ADMIN : MemberType.MEMBER);
            }
        });
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("added", roleNames(added));
        metadata.put("removed", roleNames(removed));
        audit.success(AuditAction.ROLE_ASSIGNED, actor, "USER", id, metadata);
        return mapper.toDto(user, mfaSettings.existsByUserIdAndEnabledTrue(id));
    }

    @Transactional
    public UserDto lock(IamUserPrincipal actor, UUID id) {
        User user = loadVisible(actor, id);
        requireNotSelf(actor, user, "lock your own account");
        policy.requireCanManage(actor, user);
        user.setAdminLocked(true);
        refreshTokens.revokeAllSessions(id, null, RefreshToken.REASON_SECURITY);
        audit.success(AuditAction.ACCOUNT_LOCKED, actor, "USER", id, Map.of("reason", "ADMIN_ACTION"));
        return mapper.toDto(user, null);
    }

    @Transactional
    public UserDto unlock(IamUserPrincipal actor, UUID id) {
        User user = loadVisible(actor, id);
        policy.requireCanManage(actor, user);
        user.setAdminLocked(false);
        user.setLockedUntil(null);
        user.setFailedLoginAttempts(0);
        audit.success(AuditAction.ACCOUNT_UNLOCKED, actor, "USER", id, Map.of());
        return mapper.toDto(user, null);
    }

    @Transactional
    public UserDto deactivate(IamUserPrincipal actor, UUID id) {
        User user = loadVisible(actor, id);
        requireNotSelf(actor, user, "deactivate your own account");
        policy.requireCanManage(actor, user);
        user.setStatus(UserStatus.DEACTIVATED);
        refreshTokens.revokeAllSessions(id, null, RefreshToken.REASON_SECURITY);
        audit.success(AuditAction.ACCOUNT_DEACTIVATED, actor, "USER", id, Map.of());
        return mapper.toDto(user, null);
    }

    @Transactional
    public UserDto activate(IamUserPrincipal actor, UUID id) {
        User user = loadVisible(actor, id);
        policy.requireCanManage(actor, user);
        user.setStatus(user.isEmailVerified() ? UserStatus.ACTIVE : UserStatus.PENDING_VERIFICATION);
        audit.success(AuditAction.ACCOUNT_ACTIVATED, actor, "USER", id, Map.of());
        return mapper.toDto(user, null);
    }


    @Transactional
    public void delete(IamUserPrincipal actor, UUID id) {
        User user = loadVisible(actor, id);
        requireNotSelf(actor, user, "delete your own account");
        policy.requireCanManage(actor, user);
        refreshTokens.revokeAllSessions(id, null, RefreshToken.REASON_SECURITY);
        mfaService.resetForUser(id);
        members.findByUserId(id).ifPresent(members::delete);
        user.setStatus(UserStatus.DELETED);
        user.setEmail("deleted-" + id + "@deleted.invalid");
        user.setFirstName("Deleted");
        user.setLastName("User");
        user.setDepartment(null);
        user.setJobTitle(null);
        user.setPasswordHash(null);
        user.setGoogleSubject(null);
        user.setRoles(Set.of());
        audit.success(AuditAction.USER_DELETED, actor, "USER", id, Map.of());
    }

    @Transactional
    public void resetMfa(IamUserPrincipal actor, UUID id) {
        User user = loadVisible(actor, id);
        policy.requireCanManage(actor, user);
        mfaService.resetForUser(id);
        audit.success(AuditAction.MFA_RESET, actor, "USER", id, Map.of());
    }

    @Transactional(readOnly = true)
    public MeResponse me(IamUserPrincipal actor) {
        User user = users.findById(actor.getUserId()).orElseThrow(() -> ApiException.unauthorized("Unknown user"));
        boolean mfa = mfaSettings.existsByUserIdAndEnabledTrue(user.getId());
        Organization org = user.getOrganization();
        return new MeResponse(mapper.toDto(user, mfa), actor.getPermissions().stream().sorted().toList(),
                org.isMfaRequired() && !mfa, organizationMapper.toDto(org, null));
    }

    @Transactional
    public MeResponse updateProfile(IamUserPrincipal actor, UpdateProfileRequest request) {
        User user = users.findById(actor.getUserId()).orElseThrow(() -> ApiException.unauthorized("Unknown user"));
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        audit.success(AuditAction.USER_UPDATED, actor, "USER", user.getId(), Map.of("fields", "firstName,lastName"));
        return me(actor);
    }


    User loadVisible(IamUserPrincipal actor, UUID id) {
        var found = actor.isSuperAdmin()
                ? users.findById(id)
                : users.findByIdAndOrganizationId(id, actor.getOrganizationId());
        return found.filter(u -> u.getStatus() != UserStatus.DELETED)
                .orElseThrow(() -> ApiException.notFound("User not found"));
    }

    private List<Role> resolveRoles(IamUserPrincipal actor, Organization organization, List<UUID> ids) {
        Set<UUID> distinct = new HashSet<>(ids);
        List<Role> found = roles.findAllWithPermissions(distinct);
        if (found.size() != distinct.size()) {
            throw ApiException.notFound("Role not found");
        }
        for (Role role : found) {
            policy.requireCanAssign(actor, organization, role);
        }
        return found;
    }

    private void requireNotSelf(IamUserPrincipal actor, User target, String action) {
        if (actor.getUserId().equals(target.getId())) {
            throw ApiException.forbidden("CANNOT_TARGET_SELF", "You cannot " + action);
        }
    }

    private static void requireAllowedDomain(Organization organization, String email) {
        String domain = organization.getAllowedEmailDomain();
        if (domain != null && !domain.isBlank() && !email.endsWith("@" + domain.toLowerCase())) {
            throw ApiException.badRequest("Email addresses in this organization must end with @" + domain);
        }
    }

    private static List<String> roleNames(Set<Role> roleSet) {
        return roleSet.stream().map(Role::getName).sorted().collect(Collectors.toList());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
