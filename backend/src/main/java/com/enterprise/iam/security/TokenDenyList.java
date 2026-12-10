package com.enterprise.iam.security;

import com.enterprise.iam.config.AppProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;





@Service
public class TokenDenyList {

    private final EphemeralStore store;
    private final Duration accessTtl;

    public TokenDenyList(EphemeralStore store, AppProperties properties) {
        this.store = store;
        this.accessTtl = properties.jwt().accessTtl();
    }

    public void denyToken(String jti, Instant expiresAt) {
        Duration remaining = Duration.between(Instant.now(), expiresAt);
        if (!remaining.isNegative() && !remaining.isZero()) {
            store.put("deny:jti:" + jti, remaining);
        }
    }


    public void denySession(UUID sessionId) {
        store.put("deny:sid:" + sessionId, accessTtl.plusSeconds(60));
    }

    public boolean isDenied(String jti, UUID sessionId) {
        return store.exists("deny:jti:" + jti) || store.exists("deny:sid:" + sessionId);
    }
}
