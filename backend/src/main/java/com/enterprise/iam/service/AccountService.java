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
import com.enterprise.iam.dto.AuthDtos.ChangePasswordRequest;
import com.enterprise.iam.dto.AuthDtos.RegisterRequest;
import com.enterprise.iam.exception.ApiException;
import com.enterprise.iam.repository.EmailVerificationTokenRepository;
import com.enterprise.iam.repository.OrganizationMemberRepository;
import com.enterprise.iam.repository.OrganizationRepository;
import com.enterprise.iam.repository.PasswordResetTokenRepository;
import com.enterprise.iam.repository.RoleRepository;
import com.enterprise.iam.repository.UserRepository;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.security.RateLimiter;
import com.enterprise.iam.security.crypto.TokenHasher;
import com.enterprise.iam.validation.PasswordPolicy;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class AccountService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final OrganizationRepository organizations;
    private final OrganizationMemberRepository members;
    private final RoleRepository roles;
    private final EmailVerificationTokenRepository verificationTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final OneTimeTokenService tokenService;
    private final RefreshTokenService refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notifications;
    private final AuditService audit;
    private final RateLimiter limiter;
    private final AppProperties properties;

    public AccountService(UserRepository users, OrganizationRepository organizations,
                          OrganizationMemberRepository members, RoleRepository roles,
                          EmailVerificationTokenRepository verificationTokens,
                          PasswordResetTokenRepository resetTokens, OneTimeTokenService tokenService,
                          RefreshTokenService refreshTokens, PasswordEncoder passwordEncoder,
                          NotificationService notifications, AuditService audit, RateLimiter limiter,
                          AppProperties properties) {
        this.users = users;
        this.organizations = organizations;
        this.members = members;
        this.roles = roles;
        this.verificationTokens = verificationTokens;
        this.resetTokens = resetTokens;
        this.tokenService = tokenService;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.notifications = notifications;
        this.audit = audit;
        this.limiter = limiter;
        this.properties = properties;
    }





    @Transactional
    public void register(RegisterRequest request) {
        String email = AuthService.normalizeEmail(request.email());
        requireStrongPassword(request.password(), email);
        String hash = passwordEncoder.encode(request.password());

        if (users.existsByEmail(email)) {
            notifications.sendAccountExistsNotice(email);
            return;
        }
        Organization organization = organizations.save(
                new Organization(request.organizationName().trim(), uniqueSlug(request.organizationName()), false));
        User user = new User(organization, email, request.firstName().trim(), request.lastName().trim());
        user.setPasswordHash(hash);
        user.setStatus(UserStatus.PENDING_VERIFICATION);
        user.setPasswordChangedAt(Instant.now());
        Role admin = roles.findSystemRole("ADMIN")
                .orElseThrow(() -> new IllegalStateException("System role ADMIN is missing"));
        user.setRoles(Set.of(admin));
        users.save(user);
        members.save(new OrganizationMember(organization, user, MemberType.OWNER));

        String token = tokenService.createEmailVerification(user);
        notifications.sendVerificationEmail(user.getEmail(), user.getFirstName(), token);
        audit.record(AuditAction.REGISTER, AuditOutcome.SUCCESS, organization.getId(), user.getId(),
                "USER", user.getId(), Map.of("organization", organization.getName()));
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        var token = verificationTokens.findByTokenHash(TokenHasher.sha256(rawToken))
                .filter(t -> t.isUsable(Instant.now()))
                .orElseThrow(() -> ApiException.badRequest("This link is invalid or has expired"));
        User user = token.getUser();
        token.markUsed(Instant.now());
        user.setEmailVerified(true);
        if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            user.setStatus(UserStatus.ACTIVE);
        }
        audit.record(AuditAction.EMAIL_VERIFIED, AuditOutcome.SUCCESS, user.getOrganization().getId(),
                user.getId(), "USER", user.getId(), Map.of());
    }

    @Transactional
    public void resendVerification(String rawEmail) {
        String email = AuthService.normalizeEmail(rawEmail);
        limiter.check("resend-email", TokenHasher.sha256(email), properties.rateLimit().forgotPassword());
        users.findByEmail(email)
                .filter(u -> u.getStatus() == UserStatus.PENDING_VERIFICATION && !u.isEmailVerified())
                .ifPresent(user -> notifications.sendVerificationEmail(user.getEmail(), user.getFirstName(),
                        tokenService.createEmailVerification(user)));
    }


    @Transactional
    public void forgotPassword(String rawEmail) {
        String email = AuthService.normalizeEmail(rawEmail);
        limiter.check("forgot-email", TokenHasher.sha256(email), properties.rateLimit().forgotPassword());
        users.findByEmail(email)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE || u.getStatus() == UserStatus.PENDING_VERIFICATION)
                .ifPresent(user -> {
                    String token = tokenService.createPasswordReset(user, properties.tokens().passwordResetTtl());
                    notifications.sendPasswordResetEmail(user.getEmail(), user.getFirstName(), token);
                    audit.record(AuditAction.PASSWORD_RESET_REQUESTED, AuditOutcome.SUCCESS,
                            user.getOrganization().getId(), user.getId(), "USER", user.getId(), Map.of());
                });
    }


    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        var token = resetTokens.findByTokenHash(TokenHasher.sha256(rawToken))
                .filter(t -> t.isUsable(Instant.now()))
                .orElseThrow(() -> ApiException.badRequest("This link is invalid or has expired"));
        User user = token.getUser();
        if (user.getStatus() == UserStatus.DELETED) {
            throw ApiException.badRequest("This link is invalid or has expired");
        }
        requireStrongPassword(newPassword, user.getEmail());
        Instant now = Instant.now();
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setPasswordChangedAt(now);
        user.setEmailVerified(true);
        if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            user.setStatus(UserStatus.ACTIVE);
        }
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        token.markUsed(now);
        resetTokens.invalidateUnused(user.getId(), now);
        refreshTokens.revokeAllSessions(user.getId(), null, RefreshToken.REASON_SECURITY);
        audit.record(AuditAction.PASSWORD_RESET_COMPLETED, AuditOutcome.SUCCESS, user.getOrganization().getId(),
                user.getId(), "USER", user.getId(), Map.of());
        notifications.sendPasswordChangedNotice(user.getEmail(), user.getFirstName());
    }

    @Transactional
    public void changePassword(IamUserPrincipal actor, ChangePasswordRequest request) {
        limiter.check("change-password", actor.getUserId().toString(), properties.rateLimit().loginPerEmail());
        User user = users.findById(actor.getUserId()).orElseThrow(() -> ApiException.unauthorized("Unknown user"));
        if (user.getPasswordHash() == null) {
            throw ApiException.badRequest("This account has no password yet. Use the password reset link instead.");
        }
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("The current password is not correct");
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw ApiException.badRequest("Choose a password that is different from the current one");
        }
        requireStrongPassword(request.newPassword(), user.getEmail());
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordChangedAt(Instant.now());
        int ended = refreshTokens.revokeAllSessions(user.getId(), actor.getSessionId(), RefreshToken.REASON_SECURITY);
        audit.success(AuditAction.PASSWORD_CHANGED, actor, "USER", user.getId(), Map.of("otherSessionsEnded", ended));
        notifications.sendPasswordChangedNotice(user.getEmail(), user.getFirstName());
    }

    static void requireStrongPassword(String password, String email) {
        List<String> problems = PasswordPolicy.violations(password, email);
        if (!problems.isEmpty()) {
            throw ApiException.badRequest(String.join(". ", problems));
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
