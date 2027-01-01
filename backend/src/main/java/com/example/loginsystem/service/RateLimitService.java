package com.example.loginsystem.service;

import com.example.loginsystem.state.SecurityStateStore;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class RateLimitService {
    private final SecurityStateStore stateStore;

    public RateLimitService(SecurityStateStore stateStore) {
        this.stateStore = stateStore;
    }

    public boolean allow(String key, int limit, Duration window) {
        return stateStore.incrementFixedWindow(key, window) <= limit;
    }
}
