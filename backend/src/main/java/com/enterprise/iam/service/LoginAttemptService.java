package com.enterprise.iam.service;

import com.enterprise.iam.domain.LoginAttempt;
import com.enterprise.iam.domain.User;
import com.enterprise.iam.repository.LoginAttemptRepository;
import com.enterprise.iam.util.ClientInfo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoginAttemptService {

    private final LoginAttemptRepository repository;

    public LoginAttemptService(LoginAttemptRepository repository) {
        this.repository = repository;
    }


    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String email, User user, boolean success, String failureReason) {
        repository.save(new LoginAttempt(email, user == null ? null : user.getId(),
                user == null ? null : user.getOrganization().getId(), ClientInfo.ip(), success, failureReason));
    }
}
