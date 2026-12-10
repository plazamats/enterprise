package com.enterprise.iam.security;

import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.rate-limit", name = "store", havingValue = "redis", matchIfMissing = true)
public class RedisEphemeralStore implements EphemeralStore {

    private final StringRedisTemplate redis;

    public RedisEphemeralStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public long increment(String key, Duration ttl) {
        Long value = redis.opsForValue().increment(key);
        if (value == null) {
            throw new IllegalStateException("Redis returned no value for INCR");
        }
        if (value == 1L) {
            redis.expire(key, ttl);
        }
        return value;
    }

    @Override
    public void put(String key, Duration ttl) {
        redis.opsForValue().set(key, "1", ttl);
    }

    @Override
    public boolean exists(String key) {
        return Boolean.TRUE.equals(redis.hasKey(key));
    }
}
