package com.enterprise.iam.service;

import com.enterprise.iam.domain.EmailVerificationToken;
import com.enterprise.iam.domain.PasswordResetToken;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.repository.EmailVerificationTokenRepository;
import com.enterprise.iam.repository.PasswordResetTokenRepository;
import com.enterprise.iam.security.crypto.TokenHasher;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class OneTimeTokenService {

    private final EmailVerificationTokenRepository verificationTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final com.enterprise.iam.config.AppProperties properties;

    public OneTimeTokenService(EmailVerificationTokenRepository verificationTokens,
                               PasswordResetTokenRepository resetTokens,
                               com.enterprise.iam.config.AppProperties properties) {
        this.verificationTokens = verificationTokens;
        this.resetTokens = resetTokens;
        this.properties = properties;
    }


    @Transactional
    public String createEmailVerification(User user) {
        Instant now = Instant.now();
        verificationTokens.invalidateUnused(user.getId(), now);
        String raw = TokenHasher.newToken();
        verificationTokens.save(new EmailVerificationToken(user, TokenHasher.sha256(raw),
                now.plus(properties.tokens().emailVerificationTtl())));
        return raw;
    }

    @Transactional
    public String createPasswordReset(User user, Duration ttl) {
        Instant now = Instant.now();
        resetTokens.invalidateUnused(user.getId(), now);
        String raw = TokenHasher.newToken();
        resetTokens.save(new PasswordResetToken(user, TokenHasher.sha256(raw), now.plus(ttl)));
        return raw;
    }
}
