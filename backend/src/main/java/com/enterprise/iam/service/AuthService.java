package com.enterprise.iam.service;

import com.enterprise.iam.config.AppProperties;
import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.AuditOutcome;
import com.enterprise.iam.domain.RefreshToken;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.domain.UserStatus;
import com.enterprise.iam.dto.AuthDtos.LoginRequest;
import com.enterprise.iam.dto.AuthDtos.LoginResponse;
import com.enterprise.iam.exception.ApiException;
import com.enterprise.iam.repository.MfaSettingRepository;
import com.enterprise.iam.repository.UserRepository;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.security.JwtService;
import com.enterprise.iam.security.RateLimiter;
import com.enterprise.iam.security.TokenDenyList;
import com.enterprise.iam.security.crypto.TokenHasher;
import com.enterprise.iam.util.ClientInfo;
import io.jsonwebtoken.JwtException;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class AuthService {


    public record AuthResult(LoginResponse body, String refreshToken, Duration refreshTtl, String mfaChallenge) {
    }

    private final UserRepository users;
    private final MfaSettingRepository mfaSettings;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokens;
    private final MfaService mfaService;
    private final AuditService audit;
    private final LoginAttemptService attempts;
    private final RateLimiter limiter;
    private final TokenDenyList denyList;
    private final NotificationService notifications;
    private final AppProperties properties;
    private final String dummyHash;

    public AuthService(UserRepository users, MfaSettingRepository mfaSettings, PasswordEncoder passwordEncoder,
                       JwtService jwtService, RefreshTokenService refreshTokens, MfaService mfaService,
                       AuditService audit, LoginAttemptService attempts, RateLimiter limiter,
                       TokenDenyList denyList, NotificationService notifications, AppProperties properties) {
        this.users = users;
        this.mfaSettings = mfaSettings;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokens = refreshTokens;
        this.mfaService = mfaService;
        this.audit = audit;
        this.attempts = attempts;
        this.limiter = limiter;
        this.denyList = denyList;
        this.notifications = notifications;
        this.properties = properties;
        this.dummyHash = passwordEncoder.encode(TokenHasher.newToken());
    }

    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        limiter.check("login-email", TokenHasher.sha256(email), properties.rateLimit().loginPerEmail());

        Optional<User> found = users.findByEmail(email);
        if (found.isEmpty() || found.get().getStatus() == UserStatus.DELETED) {
            passwordEncoder.matches(request.password(), dummyHash);
            attempts.record(email, null, false, "UNKNOWN_USER");
            audit.record(AuditAction.LOGIN_FAILURE, AuditOutcome.FAILURE, null, null, "USER", null,
                    Map.of("reason", "UNKNOWN_USER"));
            throw ApiException.invalidCredentials();
        }
        User user = found.get();
        Instant now = Instant.now();

        if (user.isLocked(now)) {
            passwordEncoder.matches(request.password(), dummyHash);
            attempts.record(email, user, false, "LOCKED");
            audit.record(AuditAction.LOGIN_FAILURE, AuditOutcome.FAILURE, user.getOrganization().getId(),
                    user.getId(), "USER", user.getId(), Map.of("reason", "LOCKED"));
            throw ApiException.locked("This account is locked. Try again later or contact an administrator.");
        }

        boolean passwordMatches = false;
        if (user.getPasswordHash() != null) {
            passwordMatches = passwordEncoder.matches(request.password(), user.getPasswordHash());
        } else {
            passwordEncoder.matches(request.password(), dummyHash);
        }
        if (!passwordMatches) {
            registerFailure(user, email, "BAD_PASSWORD", AuditAction.LOGIN_FAILURE);
            throw ApiException.invalidCredentials();
        }
        if (!user.isEmailVerified() || user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            attempts.record(email, user, false, "UNVERIFIED");
            throw ApiException.forbidden("EMAIL_NOT_VERIFIED", "Verify your email address before signing in");
        }
        if (user.getStatus() != UserStatus.ACTIVE || !user.getOrganization().isActive()) {
            attempts.record(email, user, false, "DISABLED");
            throw ApiException.forbidden("ACCOUNT_DISABLED", "This account is disabled");
        }
        if (mfaSettings.existsByUserIdAndEnabledTrue(user.getId())) {
            String challenge = jwtService.createMfaToken(user.getId()).token();
            return new AuthResult(LoginResponse.challenge(challenge), null, null, challenge);
        }
        return completeLogin(user, AuditAction.LOGIN_SUCCESS);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult loginWithMfa(String mfaToken, String code) {
        if (mfaToken == null || mfaToken.isBlank()) {
            throw ApiException.unauthorized("The sign-in challenge has expired. Sign in again.");
        }
        UUID userId;
        try {
            userId = jwtService.parseMfaToken(mfaToken);
        } catch (JwtException | IllegalArgumentException e) {
            throw ApiException.unauthorized("The sign-in challenge has expired. Sign in again.");
        }
        User user = users.findById(userId)
                .orElseThrow(() -> ApiException.unauthorized("The sign-in challenge has expired. Sign in again."));
        Instant now = Instant.now();
        if (user.isLocked(now)) {
            throw ApiException.locked("This account is locked. Try again later or contact an administrator.");
        }
        if (user.getStatus() != UserStatus.ACTIVE || !user.getOrganization().isActive()) {
            throw ApiException.forbidden("ACCOUNT_DISABLED", "This account is disabled");
        }
        if (!mfaService.verifyLoginCode(userId, code)) {
            registerFailure(user, user.getEmail(), "BAD_MFA_CODE", AuditAction.MFA_FAILURE);
            throw ApiException.unauthorized("The code is not valid");
        }
        return completeLogin(user, AuditAction.LOGIN_SUCCESS);
    }


    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult completeLogin(User user, AuditAction loginAction) {
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(Instant.now());
        RefreshTokenService.Issued refresh = refreshTokens.issueNewSession(user, ClientInfo.ip(), ClientInfo.userAgent());
        JwtService.IssuedToken access = jwtService.createAccessToken(user.getId(), user.getOrganization().getId(),
                refresh.token().getFamilyId());
        attempts.record(user.getEmail(), user, true, null);
        audit.record(loginAction, AuditOutcome.SUCCESS, user.getOrganization().getId(), user.getId(),
                "USER", user.getId(), Map.of());
        boolean setupRequired = user.getOrganization().isMfaRequired()
                && !mfaSettings.existsByUserIdAndEnabledTrue(user.getId());
        return new AuthResult(LoginResponse.session(access.token(), secondsUntil(access.expiresAt()), setupRequired),
                refresh.rawToken(), properties.refresh().ttl(), null);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult refresh(String rawRefreshToken) {
        if (rawRefreshToken == null) {
            throw ApiException.unauthorized("No active session");
        }
        RefreshTokenService.Rotation rotation =
                refreshTokens.rotate(rawRefreshToken, ClientInfo.ip(), ClientInfo.userAgent());
        JwtService.IssuedToken access =
                jwtService.createAccessToken(rotation.userId(), rotation.organizationId(), rotation.familyId());
        return new AuthResult(LoginResponse.session(access.token(), secondsUntil(access.expiresAt()),
                rotation.mfaSetupRequired()), rotation.rawToken(), properties.refresh().ttl(), null);
    }


    @Transactional
    public void logout(String rawRefreshToken, IamUserPrincipal principal) {
        if (rawRefreshToken != null) {
            refreshTokens.revokeByRawToken(rawRefreshToken, RefreshToken.REASON_LOGOUT).ifPresent(ref -> {
                if (principal == null || !ref.familyId().equals(principal.getSessionId())) {
                    audit.record(AuditAction.LOGOUT, AuditOutcome.SUCCESS, ref.organizationId(), ref.userId(),
                            "SESSION", ref.familyId(), Map.of());
                }
            });
        }
        if (principal != null) {
            refreshTokens.revokeFamily(principal.getSessionId(), RefreshToken.REASON_LOGOUT);
            audit.success(AuditAction.LOGOUT, principal, "SESSION", principal.getSessionId(), Map.of());
        }
    }

    @Transactional
    public void logoutEverywhere(IamUserPrincipal principal) {
        int count = refreshTokens.revokeAllSessions(principal.getUserId(), null, RefreshToken.REASON_LOGOUT);
        denyList.denySession(principal.getSessionId());
        audit.success(AuditAction.LOGOUT_ALL, principal, "USER", principal.getUserId(), Map.of("sessions", count));
    }


    private void registerFailure(User user, String email, String reason, AuditAction action) {
        int failures = user.getFailedLoginAttempts() + 1;
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("reason", reason);
        metadata.put("failedAttempts", failures);
        attempts.record(email, user, false, reason);
        audit.record(action, AuditOutcome.FAILURE, user.getOrganization().getId(), user.getId(), "USER",
                user.getId(), metadata);
        if (failures >= properties.security().maxFailedAttempts()) {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(Instant.now().plus(properties.security().lockDuration()));
            audit.record(AuditAction.ACCOUNT_LOCKED, AuditOutcome.SUCCESS, user.getOrganization().getId(),
                    user.getId(), "USER", user.getId(),
                    Map.of("reason", "TOO_MANY_FAILED_ATTEMPTS",
                            "lockMinutes", properties.security().lockDuration().toMinutes()));
            notifications.sendAccountLockedNotice(user.getEmail(), user.getFirstName());
        } else {
            user.setFailedLoginAttempts(failures);
        }
    }

    private static long secondsUntil(Instant instant) {
        return Math.max(0, Duration.between(Instant.now(), instant).getSeconds());
    }
}
