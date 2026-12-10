package com.enterprise.iam.support;

import com.enterprise.iam.service.NotificationService;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;


public class CapturingNotificationService implements NotificationService {

    private final Map<String, String> verificationTokens = new ConcurrentHashMap<>();
    private final Map<String, String> resetTokens = new ConcurrentHashMap<>();
    private final Map<String, String> inviteTokens = new ConcurrentHashMap<>();
    private final Set<String> lockedNotices = ConcurrentHashMap.newKeySet();
    private final Set<String> existsNotices = ConcurrentHashMap.newKeySet();
    private final Set<String> changedNotices = ConcurrentHashMap.newKeySet();

    @Override
    public void sendVerificationEmail(String email, String firstName, String rawToken) {
        verificationTokens.put(email, rawToken);
    }

    @Override
    public void sendInviteEmail(String email, String firstName, String organizationName, String rawToken) {
        inviteTokens.put(email, rawToken);
    }

    @Override
    public void sendPasswordResetEmail(String email, String firstName, String rawToken) {
        resetTokens.put(email, rawToken);
    }

    @Override
    public void sendPasswordChangedNotice(String email, String firstName) {
        changedNotices.add(email);
    }

    @Override
    public void sendAccountLockedNotice(String email, String firstName) {
        lockedNotices.add(email);
    }

    @Override
    public void sendAccountExistsNotice(String email) {
        existsNotices.add(email);
    }

    public String verificationToken(String email) {
        return verificationTokens.get(email);
    }

    public String resetToken(String email) {
        return resetTokens.get(email);
    }

    public String inviteToken(String email) {
        return inviteTokens.get(email);
    }

    public boolean lockedNoticeSent(String email) {
        return lockedNotices.contains(email);
    }

    public boolean existsNoticeSent(String email) {
        return existsNotices.contains(email);
    }

    public boolean changedNoticeSent(String email) {
        return changedNotices.contains(email);
    }
}
