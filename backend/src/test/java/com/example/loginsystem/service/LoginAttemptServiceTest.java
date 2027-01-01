package com.example.loginsystem.service;

import com.example.loginsystem.support.InMemorySecurityStateStore;
import com.example.loginsystem.support.TestProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class LoginAttemptServiceTest {
    @Test
    void locksAtFiveAndClearsOnSuccess() {
        InMemorySecurityStateStore store = new InMemorySecurityStateStore();
        LoginAttemptService service = new LoginAttemptService(store, TestProperties.create());

        for (int i = 0; i < 4; i++) {
            service.recordFailure("alice");
            assertThat(service.lockRemainingSeconds("alice")).isEmpty();
        }
        assertThat(store.ttlSeconds("login:fail:alice")).contains(900L);

        service.recordFailure("alice");
        assertThat(service.lockRemainingSeconds("alice")).contains(900L);

        service.clear("alice");
        assertThat(service.lockRemainingSeconds("alice")).isEmpty();
        assertThat(store.get("login:fail:alice")).isEmpty();
    }
}
