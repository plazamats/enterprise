package com.enterprise.iam.security;

import com.enterprise.iam.config.AppProperties;
import com.enterprise.iam.exception.ApiException;
import org.springframework.stereotype.Service;


@Service
public class RateLimiter {

    private final EphemeralStore store;
    private final AppProperties properties;

    public RateLimiter(EphemeralStore store, AppProperties properties) {
        this.store = store;
        this.properties = properties;
    }

    public void check(String bucket, String subject, AppProperties.Rule rule) {
        if (!properties.rateLimit().enabled()) {
            return;
        }
        long count = store.increment("rl:" + bucket + ":" + subject, rule.window());
        if (count > rule.limit()) {
            throw ApiException.tooManyRequests(rule.window().toSeconds());
        }
    }
}
