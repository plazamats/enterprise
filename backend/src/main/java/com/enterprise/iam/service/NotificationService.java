package com.enterprise.iam.service;


public interface NotificationService {

    void sendVerificationEmail(String email, String firstName, String rawToken);

    void sendInviteEmail(String email, String firstName, String organizationName, String rawToken);

    void sendPasswordResetEmail(String email, String firstName, String rawToken);

    void sendPasswordChangedNotice(String email, String firstName);

    void sendAccountLockedNotice(String email, String firstName);

    void sendAccountExistsNotice(String email);
}
