package com.example.loginsystem.security;

import com.example.loginsystem.state.SecurityStateStore;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
public class TokenBlacklistService {
    private final SecurityStateStore stateStore;

    public TokenBlacklistService(SecurityStateStore stateStore) {
        this.stateStore = stateStore;
    }

    public void revoke(String jti, Instant expiresAt) {
        long remainingMillis = Duration.between(Instant.now(), expiresAt).toMillis();
        if (remainingMillis > 0) {
            stateStore.put("jwt:blacklist:" + jti, "1", Duration.ofMillis(remainingMillis));
        }
    }

    public boolean isRevoked(String jti) {
        return stateStore.get("jwt:blacklist:" + jti).isPresent();
    }
}
