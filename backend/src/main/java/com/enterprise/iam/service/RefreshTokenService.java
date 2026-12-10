package com.enterprise.iam.service;

import com.enterprise.iam.config.AppProperties;
import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.AuditOutcome;
import com.enterprise.iam.domain.RefreshToken;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.domain.UserStatus;
import com.enterprise.iam.dto.AuthDtos.SessionDto;
import com.enterprise.iam.exception.ApiException;
import com.enterprise.iam.repository.MfaSettingRepository;
import com.enterprise.iam.repository.RefreshTokenRepository;
import com.enterprise.iam.security.TokenDenyList;
import com.enterprise.iam.security.crypto.TokenHasher;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;






@Service
public class RefreshTokenService {

    public record Issued(String rawToken, RefreshToken token) {
    }

    public record Rotation(UUID userId, UUID organizationId, UUID familyId, String rawToken,
                           boolean mfaSetupRequired) {
    }

    public record SessionRef(UUID userId, UUID organizationId, UUID familyId) {
    }

    private final RefreshTokenRepository tokens;
    private final MfaSettingRepository mfaSettings;
    private final TokenDenyList denyList;
    private final AuditService audit;
    private final AppProperties properties;

    public RefreshTokenService(RefreshTokenRepository tokens, MfaSettingRepository mfaSettings,
                               TokenDenyList denyList, AuditService audit, AppProperties properties) {
        this.tokens = tokens;
        this.mfaSettings = mfaSettings;
        this.denyList = denyList;
        this.audit = audit;
        this.properties = properties;
    }


    @Transactional
    public Issued issueNewSession(User user, String ip, String userAgent) {
        return issue(user, UUID.randomUUID(), ip, userAgent);
    }

    private Issued issue(User user, UUID familyId, String ip, String userAgent) {
        String raw = TokenHasher.newToken();
        Instant now = Instant.now();
        RefreshToken token = tokens.save(new RefreshToken(user, familyId, TokenHasher.sha256(raw), now,
                now.plus(properties.refresh().ttl()), ip, userAgent));
        return new Issued(raw, token);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Rotation rotate(String rawToken, String ip, String userAgent) {
        RefreshToken current = tokens.findByTokenHashForUpdate(TokenHasher.sha256(rawToken))
                .orElseThrow(() -> ApiException.unauthorized("Invalid refresh token"));
        User user = current.getUser();
        UUID userId = user.getId();
        UUID orgId = user.getOrganization().getId();
        UUID familyId = current.getFamilyId();
        Instant now = Instant.now();

        if (current.getRevokedAt() != null) {
            if (RefreshToken.REASON_ROTATED.equals(current.getRevokedReason())) {
                tokens.revokeFamily(familyId, now, RefreshToken.REASON_REUSE);
                denyList.denySession(familyId);
                audit.record(AuditAction.REFRESH_TOKEN_REUSE_DETECTED, AuditOutcome.FAILURE, orgId, userId,
                        "SESSION", familyId, Map.of());
            }
            throw ApiException.unauthorized("Invalid refresh token");
        }
        if (!current.getExpiresAt().isAfter(now)) {
            current.revoke(now, RefreshToken.REASON_EXPIRED);
            throw ApiException.unauthorized("Session expired");
        }
        if (user.getStatus() != UserStatus.ACTIVE || !user.getOrganization().isActive() || user.isLocked(now)) {
            tokens.revokeFamily(familyId, now, RefreshToken.REASON_SECURITY);
            denyList.denySession(familyId);
            throw ApiException.unauthorized("Session is no longer valid");
        }

        Issued next = issue(user, familyId, ip, userAgent);
        current.revoke(now, RefreshToken.REASON_ROTATED);
        current.setReplacedBy(next.token().getId());
        boolean mfaSetupRequired = user.getOrganization().isMfaRequired()
                && !mfaSettings.existsByUserIdAndEnabledTrue(userId);
        return new Rotation(userId, orgId, familyId, next.rawToken(), mfaSetupRequired);
    }


    @Transactional
    public Optional<SessionRef> revokeByRawToken(String rawToken, String reason) {
        return tokens.findByTokenHashForUpdate(TokenHasher.sha256(rawToken)).map(token -> {
            User user = token.getUser();
            SessionRef ref = new SessionRef(user.getId(), user.getOrganization().getId(), token.getFamilyId());
            tokens.revokeFamily(ref.familyId(), Instant.now(), reason);
            denyList.denySession(ref.familyId());
            return ref;
        });
    }

    @Transactional
    public void revokeFamily(UUID familyId, String reason) {
        tokens.revokeFamily(familyId, Instant.now(), reason);
        denyList.denySession(familyId);
    }


    @Transactional
    public int revokeAllSessions(UUID userId, UUID exceptFamilyId, String reason) {
        int count = 0;
        for (UUID family : tokens.findActiveFamilies(userId)) {
            if (!family.equals(exceptFamilyId)) {
                tokens.revokeFamily(family, Instant.now(), reason);
                denyList.denySession(family);
                count++;
            }
        }
        return count;
    }

    @Transactional(readOnly = true)
    public List<SessionDto> sessions(UUID userId, UUID currentSessionId) {
        return tokens.findActiveByUser(userId, Instant.now()).stream()
                .map(t -> new SessionDto(t.getFamilyId(), t.getIssuedAt(), t.getExpiresAt(), t.getIpAddress(),
                        t.getUserAgent(), t.getFamilyId().equals(currentSessionId)))
                .toList();
    }


    @Transactional
    public void revokeOwnSession(UUID userId, UUID sessionId) {
        boolean owned = tokens.findActiveByUser(userId, Instant.now()).stream()
                .anyMatch(t -> t.getFamilyId().equals(sessionId));
        if (!owned) {
            throw ApiException.notFound("Session not found");
        }
        revokeFamily(sessionId, RefreshToken.REASON_REVOKED);
    }
}
