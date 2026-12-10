package com.enterprise.iam.service;

import com.enterprise.iam.config.AppProperties;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;


@Service
public class EmailNotificationService implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);

    private final JavaMailSender mailSender;
    private final AppProperties properties;

    public EmailNotificationService(JavaMailSender mailSender, AppProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    @Async
    public void sendVerificationEmail(String email, String firstName, String rawToken) {
        send(email, "Verify your email address",
                "Hello " + firstName + ",\n\nConfirm your email address to activate your account:\n"
                        + link("/verify-email", rawToken) + "\n\nThe link expires in "
                        + properties.tokens().emailVerificationTtl().toHours() + " hours. "
                        + "If you did not sign up, ignore this message.");
    }

    @Override
    @Async
    public void sendInviteEmail(String email, String firstName, String organizationName, String rawToken) {
        send(email, "You have been invited to " + organizationName,
                "Hello " + firstName + ",\n\nAn administrator created an account for you at " + organizationName
                        + ". Choose your password here:\n" + link("/reset-password", rawToken)
                        + "\n\nThe link expires in " + properties.tokens().inviteTtl().toHours() + " hours.");
    }

    @Override
    @Async
    public void sendPasswordResetEmail(String email, String firstName, String rawToken) {
        send(email, "Reset your password",
                "Hello " + firstName + ",\n\nUse this link to choose a new password:\n"
                        + link("/reset-password", rawToken) + "\n\nThe link expires in "
                        + properties.tokens().passwordResetTtl().toMinutes() + " minutes. "
                        + "If you did not ask for a reset, you can ignore this message.");
    }

    @Override
    @Async
    public void sendPasswordChangedNotice(String email, String firstName) {
        send(email, "Your password was changed",
                "Hello " + firstName + ",\n\nThe password for your account was just changed and all other "
                        + "sessions were signed out. If this was not you, reset your password now and contact "
                        + "your administrator.");
    }

    @Override
    @Async
    public void sendAccountLockedNotice(String email, String firstName) {
        send(email, "Your account was temporarily locked",
                "Hello " + firstName + ",\n\nThere were several failed sign-in attempts on your account, so it "
                        + "was locked for " + properties.security().lockDuration().toMinutes() + " minutes. "
                        + "If this was not you, reset your password after the lock expires.");
    }

    @Override
    @Async
    public void sendAccountExistsNotice(String email) {
        send(email, "You already have an account",
                "Someone tried to register with this email address, but an account already exists. "
                        + "If it was you, sign in or use the password reset link on the sign-in page.");
    }

    private String link(String path, String token) {
        String base = properties.frontendUrl().replaceAll("/+$", "");
        return base + path + "?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    private void send(String to, String subject, String body) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(properties.mail().from());
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
        } catch (MailException e) {
            log.warn("Could not send email '{}': {}", subject, e.getClass().getSimpleName());
        }
    }
}
