package com.enterprise.iam.security;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.rate-limit", name = "store", havingValue = "memory")
public class InMemoryEphemeralStore implements EphemeralStore {

    private record Entry(long count, long expiresAtMillis) {
    }

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();

    @Override
    public long increment(String key, Duration ttl) {
        long now = System.currentTimeMillis();
        purgeIfLarge(now);
        return entries.compute(key, (k, existing) -> existing == null || existing.expiresAtMillis() <= now
                ? new Entry(1, now + ttl.toMillis())
                : new Entry(existing.count() + 1, existing.expiresAtMillis())).count();
    }

    @Override
    public void put(String key, Duration ttl) {
        long now = System.currentTimeMillis();
        purgeIfLarge(now);
        entries.put(key, new Entry(1, now + ttl.toMillis()));
    }

    @Override
    public boolean exists(String key) {
        Entry entry = entries.get(key);
        return entry != null && entry.expiresAtMillis() > System.currentTimeMillis();
    }

    private void purgeIfLarge(long now) {
        if (entries.size() > 10_000) {
            entries.entrySet().removeIf(e -> e.getValue().expiresAtMillis() <= now);
        }
    }
}
