package com.enterprise.iam.service;

import com.enterprise.iam.config.AppProperties;
import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.MemberType;
import com.enterprise.iam.domain.Organization;
import com.enterprise.iam.domain.OrganizationMember;
import com.enterprise.iam.domain.OrganizationStatus;
import com.enterprise.iam.domain.RefreshToken;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.domain.UserStatus;
import com.enterprise.iam.dto.OrganizationDtos.CreateOrganizationRequest;
import com.enterprise.iam.dto.OrganizationDtos.MemberDto;
import com.enterprise.iam.dto.OrganizationDtos.OrganizationDto;
import com.enterprise.iam.dto.OrganizationDtos.UpdateOrganizationRequest;
import com.enterprise.iam.dto.PageResponse;
import com.enterprise.iam.exception.ApiException;
import com.enterprise.iam.mapper.OrganizationMapper;
import com.enterprise.iam.repository.OrganizationMemberRepository;
import com.enterprise.iam.repository.OrganizationRepository;
import com.enterprise.iam.repository.RoleRepository;
import com.enterprise.iam.repository.UserRepository;
import com.enterprise.iam.security.AccessPolicy;
import com.enterprise.iam.security.IamUserPrincipal;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class OrganizationService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final OrganizationRepository organizations;
    private final OrganizationMemberRepository members;
    private final UserRepository users;
    private final RoleRepository roles;
    private final AccessPolicy policy;
    private final AuditService audit;
    private final OneTimeTokenService tokenService;
    private final NotificationService notifications;
    private final RefreshTokenService refreshTokens;
    private final OrganizationMapper mapper;
    private final AppProperties properties;

    public OrganizationService(OrganizationRepository organizations, OrganizationMemberRepository members,
                               UserRepository users, RoleRepository roles, AccessPolicy policy, AuditService audit,
                               OneTimeTokenService tokenService, NotificationService notifications,
                               RefreshTokenService refreshTokens, OrganizationMapper mapper,
                               AppProperties properties) {
        this.organizations = organizations;
        this.members = members;
        this.users = users;
        this.roles = roles;
        this.policy = policy;
        this.audit = audit;
        this.tokenService = tokenService;
        this.notifications = notifications;
        this.refreshTokens = refreshTokens;
        this.mapper = mapper;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public PageResponse<OrganizationDto> list(IamUserPrincipal actor, Pageable pageable) {
        if (actor.isSuperAdmin()) {
            Page<Organization> page = organizations.findAll(pageable);
            return PageResponse.of(page, org -> mapper.toDto(org, members.countByOrganizationId(org.getId())));
        }
        Organization own = organizations.findById(actor.getOrganizationId())
                .orElseThrow(() -> ApiException.notFound("Organization not found"));
        Page<Organization> page = new PageImpl<>(List.of(own), pageable, 1);
        return PageResponse.of(page, org -> mapper.toDto(org, members.countByOrganizationId(org.getId())));
    }

    @Transactional(readOnly = true)
    public OrganizationDto get(IamUserPrincipal actor, UUID id) {
        Organization org = load(actor, id);
        return mapper.toDto(org, members.countByOrganizationId(id));
    }

    @Transactional
    public OrganizationDto create(IamUserPrincipal actor, CreateOrganizationRequest request) {
        if (!actor.isSuperAdmin()) {
            throw ApiException.forbidden("FORBIDDEN", "Only platform administrators can create organizations");
        }
        String email = AuthService.normalizeEmail(request.adminEmail());
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "A user with this email already exists");
        }
        Organization org = organizations.save(new Organization(request.name().trim(), uniqueSlug(request.name()), false));
        User admin = new User(org, email, request.adminFirstName().trim(), request.adminLastName().trim());
        admin.setStatus(UserStatus.PENDING_VERIFICATION);
        admin.setCreatedBy(actor.getUserId());
        admin.setRoles(Set.of(roles.findSystemRole("ADMIN")
                .orElseThrow(() -> new IllegalStateException("System role ADMIN is missing"))));
        users.save(admin);
        members.save(new OrganizationMember(org, admin, MemberType.OWNER));
        String token = tokenService.createPasswordReset(admin, properties.tokens().inviteTtl());
        notifications.sendInviteEmail(admin.getEmail(), admin.getFirstName(), org.getName(), token);
        audit.success(AuditAction.ORGANIZATION_CREATED, actor, "ORGANIZATION", org.getId(),
                Map.of("name", org.getName()));
        return mapper.toDto(org, 1L);
    }

    @Transactional
    public OrganizationDto update(IamUserPrincipal actor, UUID id, UpdateOrganizationRequest request) {
        Organization org = load(actor, id);
        List<String> changed = new ArrayList<>();
        if (request.name() != null && !request.name().isBlank()) {
            org.setName(request.name().trim());
            changed.add("name");
        }
        if (request.mfaRequired() != null) {
            org.setMfaRequired(request.mfaRequired());
            changed.add("mfaRequired");
        }
        if (request.allowedEmailDomain() != null) {
            String domain = request.allowedEmailDomain().trim().toLowerCase(Locale.ROOT);
            org.setAllowedEmailDomain(domain.isEmpty() ? null : domain);
            changed.add("allowedEmailDomain");
        }
        audit.success(AuditAction.ORGANIZATION_UPDATED, actor, "ORGANIZATION", id,
                Map.of("fields", String.join(",", changed)));
        return mapper.toDto(org, members.countByOrganizationId(id));
    }

    @Transactional
    public OrganizationDto suspend(IamUserPrincipal actor, UUID id) {
        requireSuperAdmin(actor);
        Organization org = load(actor, id);
        if (org.isPlatform()) {
            throw ApiException.forbidden("PLATFORM_ORGANIZATION_PROTECTED", "The platform organization cannot be suspended");
        }
        org.setStatus(OrganizationStatus.SUSPENDED);
        for (UUID userId : members.findUserIds(id)) {
            refreshTokens.revokeAllSessions(userId, null, RefreshToken.REASON_SECURITY);
        }
        audit.success(AuditAction.ORGANIZATION_SUSPENDED, actor, "ORGANIZATION", id, Map.of());
        return mapper.toDto(org, members.countByOrganizationId(id));
    }

    @Transactional
    public OrganizationDto activate(IamUserPrincipal actor, UUID id) {
        requireSuperAdmin(actor);
        Organization org = load(actor, id);
        org.setStatus(OrganizationStatus.ACTIVE);
        audit.success(AuditAction.ORGANIZATION_ACTIVATED, actor, "ORGANIZATION", id, Map.of());
        return mapper.toDto(org, members.countByOrganizationId(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<MemberDto> members(IamUserPrincipal actor, UUID id, Pageable pageable) {
        load(actor, id);
        return PageResponse.of(members.findByOrganizationId(id, pageable), mapper::toDto);
    }

    private Organization load(IamUserPrincipal actor, UUID id) {
        policy.requireTenantAccess(actor, id);
        return organizations.findById(id).orElseThrow(() -> ApiException.notFound("Organization not found"));
    }

    private static void requireSuperAdmin(IamUserPrincipal actor) {
        if (!actor.isSuperAdmin()) {
            throw ApiException.forbidden("FORBIDDEN", "Only platform administrators can do this");
        }
    }

    private String uniqueSlug(String name) {
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (base.isEmpty()) {
            base = "org";
        }
        if (base.length() > 60) {
            base = base.substring(0, 60);
        }
        String slug;
        do {
            byte[] suffix = new byte[3];
            RANDOM.nextBytes(suffix);
            slug = base + "-" + HexFormat.of().formatHex(suffix);
        } while (organizations.existsBySlug(slug));
        return slug;
    }
}
