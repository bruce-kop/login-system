package com.example.loginsystem.state;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;

public interface SecurityStateStore {
    void put(String key, String value, Duration ttl);
    Optional<String> get(String key);
    String consume(String key);
    long incrementAndExpire(String key, Duration ttl);
    long incrementFixedWindow(String key, Duration ttl);
    Optional<Long> ttlSeconds(String key);
    void addToSet(String key, String value);
    Set<String> members(String key);
    void removeFromSet(String key, String value);
    void expire(String key, Duration ttl);
    void delete(String key);
    void deleteByPrefix(String prefix);
}
