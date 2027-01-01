package com.example.loginsystem.support;

import com.example.loginsystem.state.SecurityStateStore;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class InMemorySecurityStateStore implements SecurityStateStore {
    private final Map<String, String> values = new HashMap<>();
    private final Map<String, Set<String>> sets = new HashMap<>();
    private final Map<String, Long> ttls = new HashMap<>();

    @Override
    public void put(String key, String value, Duration ttl) {
        values.put(key, value);
        ttls.put(key, ttl.toSeconds());
    }

    @Override
    public Optional<String> get(String key) {
        return Optional.ofNullable(values.get(key));
    }

    @Override
    public String consume(String key) {
        ttls.remove(key);
        return values.remove(key);
    }

    @Override
    public long incrementAndExpire(String key, Duration ttl) {
        long value = increment(key);
        ttls.put(key, ttl.toSeconds());
        return value;
    }

    @Override
    public long incrementFixedWindow(String key, Duration ttl) {
        long value = increment(key);
        ttls.putIfAbsent(key, ttl.toSeconds());
        return value;
    }

    @Override
    public Optional<Long> ttlSeconds(String key) {
        return Optional.ofNullable(ttls.get(key));
    }

    @Override
    public void addToSet(String key, String value) {
        sets.computeIfAbsent(key, ignored -> new HashSet<>()).add(value);
    }

    @Override
    public Set<String> members(String key) {
        return Set.copyOf(sets.getOrDefault(key, Set.of()));
    }

    @Override
    public void removeFromSet(String key, String value) {
        sets.getOrDefault(key, Set.of()).remove(value);
    }

    @Override
    public void expire(String key, Duration ttl) {
        ttls.put(key, ttl.toSeconds());
    }

    @Override
    public void delete(String key) {
        values.remove(key);
        sets.remove(key);
        ttls.remove(key);
    }

    @Override
    public void deleteByPrefix(String prefix) {
        values.keySet().removeIf(key -> key.startsWith(prefix));
        sets.keySet().removeIf(key -> key.startsWith(prefix));
        ttls.keySet().removeIf(key -> key.startsWith(prefix));
    }

    private long increment(String key) {
        long value = Long.parseLong(values.getOrDefault(key, "0")) + 1;
        values.put(key, Long.toString(value));
        return value;
    }
}
