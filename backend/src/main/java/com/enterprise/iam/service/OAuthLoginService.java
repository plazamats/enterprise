package com.enterprise.iam.service;

import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.AuditOutcome;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.domain.UserStatus;
import com.enterprise.iam.exception.ApiException;
import com.enterprise.iam.repository.MfaSettingRepository;
import com.enterprise.iam.repository.UserRepository;
import com.enterprise.iam.security.JwtService;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;






@Service
public class OAuthLoginService {


    public record Outcome(AuthService.AuthResult session, String mfaChallenge) {
    }

    private final UserRepository users;
    private final MfaSettingRepository mfaSettings;
    private final AuthService authService;
    private final JwtService jwtService;
    private final AuditService audit;

    public OAuthLoginService(UserRepository users, MfaSettingRepository mfaSettings, AuthService authService,
                             JwtService jwtService, AuditService audit) {
        this.users = users;
        this.mfaSettings = mfaSettings;
        this.authService = authService;
        this.jwtService = jwtService;
        this.audit = audit;
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Outcome handle(OAuth2User principal) {
        String subject = principal.getAttribute("sub");
        String email = principal.getAttribute("email");
        Boolean verified = principal.getAttribute("email_verified");
        if (subject == null || email == null || !Boolean.TRUE.equals(verified)) {
            failure(null, "EMAIL_NOT_VERIFIED_BY_PROVIDER");
            throw ApiException.forbidden("oauth_email_unverified", "Google did not confirm this email address");
        }
        Optional<User> bySubject = users.findByGoogleSubject(subject);
        User user;
        if (bySubject.isPresent()) {
            user = bySubject.get();
        } else {
            user = users.findByEmail(AuthService.normalizeEmail(email)).orElse(null);
            if (user == null) {
                failure(null, "NO_ACCOUNT");
                throw ApiException.notFound("oauth_no_account");
            }
            if (user.getGoogleSubject() != null && !user.getGoogleSubject().equals(subject)) {
                failure(user, "DIFFERENT_GOOGLE_ACCOUNT");
                throw ApiException.conflict("oauth_conflict", "This account is linked to another Google identity");
            }
            link(user, subject);
        }
        Instant now = Instant.now();
        if (user.getStatus() == UserStatus.DELETED) {
            failure(user, "DELETED");
            throw ApiException.notFound("oauth_no_account");
        }
        if (user.isLocked(now)) {
            failure(user, "LOCKED");
            throw ApiException.locked("oauth_account_locked");
        }
        if (user.getStatus() != UserStatus.ACTIVE || !user.getOrganization().isActive()) {
            failure(user, "DISABLED");
            throw ApiException.forbidden("oauth_account_disabled", "This account is disabled");
        }
        if (mfaSettings.existsByUserIdAndEnabledTrue(user.getId())) {
            return new Outcome(null, jwtService.createMfaToken(user.getId()).token());
        }
        return new Outcome(authService.completeLogin(user, AuditAction.OAUTH_LOGIN_SUCCESS), null);
    }

    private void link(User user, String subject) {
        if (!user.isEmailVerified()) {
            user.setPasswordHash(null);
            user.setEmailVerified(true);
        }
        if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            user.setStatus(UserStatus.ACTIVE);
        }
        user.setGoogleSubject(subject);
    }

    private void failure(User user, String reason) {
        audit.record(AuditAction.OAUTH_LOGIN_FAILURE, AuditOutcome.FAILURE,
                user == null ? null : user.getOrganization().getId(), user == null ? null : user.getId(),
                "USER", user == null ? null : user.getId(), Map.of("reason", reason));
    }
}
