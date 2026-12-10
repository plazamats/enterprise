package com.enterprise.iam.security;

import java.time.Duration;


public interface EphemeralStore {


    long increment(String key, Duration ttl);

    void put(String key, Duration ttl);

    boolean exists(String key);
}
