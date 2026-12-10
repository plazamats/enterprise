package com.enterprise.iam.service;

import com.enterprise.iam.config.AppProperties;
import com.enterprise.iam.domain.AuditAction;
import com.enterprise.iam.domain.MfaSetting;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.dto.MfaDtos.SetupResponse;
import com.enterprise.iam.exception.ApiException;
import com.enterprise.iam.repository.MfaSettingRepository;
import com.enterprise.iam.repository.UserRepository;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.security.RateLimiter;
import com.enterprise.iam.security.crypto.AesGcmCipher;
import com.enterprise.iam.security.crypto.Base32;
import com.enterprise.iam.security.crypto.Totp;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class MfaService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final MfaSettingRepository settings;
    private final UserRepository users;
    private final AesGcmCipher cipher;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;
    private final RateLimiter limiter;
    private final AppProperties properties;

    public MfaService(MfaSettingRepository settings, UserRepository users, AesGcmCipher cipher,
                      PasswordEncoder passwordEncoder, AuditService audit, RateLimiter limiter,
                      AppProperties properties) {
        this.settings = settings;
        this.users = users;
        this.cipher = cipher;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.limiter = limiter;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public boolean isEnabled(UUID userId) {
        return settings.existsByUserIdAndEnabledTrue(userId);
    }

    @Transactional
    public SetupResponse setup(IamUserPrincipal actor) {
        User user = users.findById(actor.getUserId()).orElseThrow(() -> ApiException.unauthorized("Unknown user"));
        Optional<MfaSetting> existing = settings.findByUserId(user.getId());
        if (existing.isPresent() && existing.get().isEnabled()) {
            throw ApiException.conflict("MFA_ALREADY_ENABLED", "Multi-factor authentication is already enabled");
        }
        byte[] secret = new byte[20];
        RANDOM.nextBytes(secret);
        String base32 = Base32.encode(secret);
        String encrypted = cipher.encrypt(base32);
        if (existing.isPresent()) {
            existing.get().setSecretEncrypted(encrypted);
        } else {
            settings.save(new MfaSetting(user, encrypted));
        }
        String issuer = properties.security().mfaIssuer();
        String label = urlEncode(issuer + ":" + user.getEmail());
        String uri = "otpauth://totp/" + label + "?secret=" + base32 + "&issuer=" + urlEncode(issuer)
                + "&algorithm=SHA1&digits=6&period=30";
        return new SetupResponse(base32, uri);
    }

    @Transactional
    public void enable(IamUserPrincipal actor, String code) {
        limiter.check("mfa-enable", actor.getUserId().toString(), properties.rateLimit().mfa());
        MfaSetting setting = settings.findByUserId(actor.getUserId())
                .orElseThrow(() -> ApiException.badRequest("Start MFA setup first"));
        if (setting.isEnabled()) {
            throw ApiException.conflict("MFA_ALREADY_ENABLED", "Multi-factor authentication is already enabled");
        }
        long step = Totp.verify(Base32.decode(cipher.decrypt(setting.getSecretEncrypted())), code, Instant.now(), 1);
        if (step < 0) {
            throw ApiException.badRequest("The code is not valid. Check your authenticator app and try again.");
        }
        setting.enable();
        setting.setLastUsedStep(step);
        audit.success(AuditAction.MFA_ENABLED, actor, "USER", actor.getUserId(), Map.of());
    }

    @Transactional
    public void disable(IamUserPrincipal actor, String password, String code) {
        limiter.check("mfa-disable", actor.getUserId().toString(), properties.rateLimit().mfa());
        User user = users.findById(actor.getUserId()).orElseThrow(() -> ApiException.unauthorized("Unknown user"));
        if (user.getOrganization().isMfaRequired()) {
            throw ApiException.conflict("MFA_REQUIRED_BY_ORGANIZATION",
                    "Your organization requires multi-factor authentication");
        }
        MfaSetting setting = settings.findByUserId(user.getId())
                .filter(MfaSetting::isEnabled)
                .orElseThrow(() -> ApiException.badRequest("Multi-factor authentication is not enabled"));
        boolean passwordOk = user.getPasswordHash() != null && passwordEncoder.matches(password, user.getPasswordHash());
        if (!passwordOk || !consumeCode(setting, code)) {
            throw ApiException.badRequest("The password or code is not correct");
        }
        settings.delete(setting);
        audit.success(AuditAction.MFA_DISABLED, actor, "USER", actor.getUserId(), Map.of());
    }


    @Transactional
    public boolean verifyLoginCode(UUID userId, String code) {
        return settings.findByUserId(userId).filter(MfaSetting::isEnabled)
                .map(setting -> consumeCode(setting, code)).orElse(false);
    }

    @Transactional
    public void resetForUser(UUID userId) {
        settings.deleteByUserId(userId);
    }

    private boolean consumeCode(MfaSetting setting, String code) {
        long step = Totp.verify(Base32.decode(cipher.decrypt(setting.getSecretEncrypted())), code, Instant.now(), 1);
        if (step < 0) {
            return false;
        }
        Long last = setting.getLastUsedStep();
        if (last != null && step <= last) {
            return false;
        }
        setting.setLastUsedStep(step);
        return true;
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
