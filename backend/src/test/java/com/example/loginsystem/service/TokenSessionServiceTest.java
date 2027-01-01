package com.example.loginsystem.service;

import com.example.loginsystem.domain.UserAccount;
import com.example.loginsystem.repository.UserAccountRepository;
import com.example.loginsystem.security.JwtService;
import com.example.loginsystem.support.InMemorySecurityStateStore;
import com.example.loginsystem.support.TestProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TokenSessionServiceTest {
    @Test
    void refreshTokenRotatesOnceAndRevokeAllRemovesUserSessions() {
        InMemorySecurityStateStore store = new InMemorySecurityStateStore();
        JwtService jwt = mock(JwtService.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        UserAccount user = new UserAccount("alice", "hash", "alice@example.com");
        when(users.findByUsername("alice")).thenReturn(Optional.of(user));
        when(jwt.issue("alice")).thenReturn(
                new JwtService.IssuedToken("access", "jti", Instant.now().plusSeconds(900), 900));
        TokenSessionService service = new TokenSessionService(jwt, new ObjectMapper().findAndRegisterModules(),
                store, users, TestProperties.create());

        String first = service.issueRefresh("alice");
        TokenSessionService.RotatedSession rotated = service.rotate(first);
        String second = rotated.refreshToken();

        assertThat(second).isNotEqualTo(first).matches("[A-Za-z0-9_-]{43}");
        assertThat(store.get("refresh:" + first)).isEmpty();
        assertThat(store.get("refresh:" + second)).isPresent();
        assertThatThrownBy(() -> service.rotate(first)).isInstanceOf(RuntimeException.class);

        service.revokeAll("alice");
        assertThat(store.get("refresh:" + second)).isEmpty();
    }
}
