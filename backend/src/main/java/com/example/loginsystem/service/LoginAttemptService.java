package com.example.loginsystem.service;

import com.example.loginsystem.config.AppProperties;
import com.example.loginsystem.state.SecurityStateStore;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

@Service
public class LoginAttemptService {
    private final SecurityStateStore stateStore;
    private final AppProperties properties;

    public LoginAttemptService(SecurityStateStore stateStore, AppProperties properties) {
        this.stateStore = stateStore;
        this.properties = properties;
    }

    public Optional<Long> lockRemainingSeconds(String username) {
        String key = key(username);
        long failures = stateStore.get(key).map(LoginAttemptService::parse).orElse(0L);
        if (failures < properties.login().maxFails()) {
            return Optional.empty();
        }
        return Optional.of(stateStore.ttlSeconds(key).orElse(properties.login().lockSeconds()));
    }

    public void recordFailure(String username) {
        stateStore.incrementAndExpire(key(username), Duration.ofSeconds(properties.login().lockSeconds()));
    }

    public void clear(String username) {
        stateStore.delete(key(username));
    }

    private static long parse(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            return 0L;
        }
    }

    private static String key(String username) {
        return "login:fail:" + username;
    }
}
