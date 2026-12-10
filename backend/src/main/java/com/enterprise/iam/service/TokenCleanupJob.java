package com.enterprise.iam.service;

import com.enterprise.iam.repository.EmailVerificationTokenRepository;
import com.enterprise.iam.repository.LoginAttemptRepository;
import com.enterprise.iam.repository.PasswordResetTokenRepository;
import com.enterprise.iam.repository.RefreshTokenRepository;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;


@Component
public class TokenCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(TokenCleanupJob.class);

    private final RefreshTokenRepository refreshTokens;
    private final EmailVerificationTokenRepository verificationTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final LoginAttemptRepository loginAttempts;

    public TokenCleanupJob(RefreshTokenRepository refreshTokens, EmailVerificationTokenRepository verificationTokens,
                           PasswordResetTokenRepository resetTokens, LoginAttemptRepository loginAttempts) {
        this.refreshTokens = refreshTokens;
        this.verificationTokens = verificationTokens;
        this.resetTokens = resetTokens;
        this.loginAttempts = loginAttempts;
    }

    @Scheduled(cron = "0 30 3 * * *", zone = "UTC")
    @Transactional
    public void purge() {
        Instant now = Instant.now();
        int refresh = refreshTokens.deleteExpiredBefore(now.minus(Duration.ofDays(7)));
        int verification = verificationTokens.deleteExpiredBefore(now.minus(Duration.ofDays(7)));
        int reset = resetTokens.deleteExpiredBefore(now.minus(Duration.ofDays(7)));
        int attempts = loginAttempts.deleteOlderThan(now.minus(Duration.ofDays(90)));
        log.info("Cleanup removed {} refresh tokens, {} verification tokens, {} reset tokens, {} login attempts",
                refresh, verification, reset, attempts);
    }
}
