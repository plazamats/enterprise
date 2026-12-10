package com.enterprise.iam.security;

import com.enterprise.iam.repository.MfaSettingRepository;
import com.enterprise.iam.repository.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PrincipalLoader {

    private final UserRepository users;
    private final MfaSettingRepository mfaSettings;

    public PrincipalLoader(UserRepository users, MfaSettingRepository mfaSettings) {
        this.users = users;
        this.mfaSettings = mfaSettings;
    }

    @Transactional(readOnly = true)
    public Optional<IamUserPrincipal> load(UUID userId, UUID sessionId, String tokenId) {
        return users.findWithAuthorities(userId)
                .map(user -> IamUserPrincipal.from(user, sessionId, tokenId,
                        mfaSettings.existsByUserIdAndEnabledTrue(userId)));
    }
}
