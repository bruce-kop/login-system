package com.example.loginsystem.service;

import com.example.loginsystem.api.AppException;
import com.example.loginsystem.api.ErrorCode;
import com.example.loginsystem.domain.UserAccount;
import com.example.loginsystem.repository.UserAccountRepository;
import com.example.loginsystem.support.InMemorySecurityStateStore;
import com.example.loginsystem.support.TestProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PasswordResetServiceTest {
    private InMemorySecurityStateStore store;
    private UserAccountRepository users;
    private RateLimitService rateLimit;
    private PasswordEncoder encoder;
    private MailService mail;
    private TokenSessionService sessions;
    private AuditService audit;
    private PasswordResetService service;
    private final RequestInfo requestInfo = new RequestInfo("127.0.0.1", "JUnit");

    @BeforeEach
    void setUp() {
        store = new InMemorySecurityStateStore();
        users = mock(UserAccountRepository.class);
        rateLimit = mock(RateLimitService.class);
        encoder = mock(PasswordEncoder.class);
        mail = mock(MailService.class);
        sessions = mock(TokenSessionService.class);
        audit = mock(AuditService.class);
        when(rateLimit.allow(anyString(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any())).thenReturn(true);
        service = new PasswordResetService(users, store, rateLimit, encoder, mail, sessions, audit,
                TestProperties.create());
    }

    @Test
    void storesSixDigitCodeAndMailsExistingUser() {
        when(users.findByUsername("alice")).thenReturn(Optional.of(new UserAccount(
                "alice", "hash", "alice@example.com")));

        service.requestCode("alice", requestInfo);

        String code = store.get("pwd:reset:alice").orElseThrow();
        assertThat(code).matches("\\d{6}");
        verify(mail).sendPasswordResetCode("alice@example.com", code);
    }

    @Test
    void registeredUserWithoutEmailGetsGenericResponseWithoutAttemptingMail() {
        when(users.findByUsername("new-user")).thenReturn(Optional.of(
                new UserAccount("new-user", "hash", null)));

        service.requestCode("new-user", requestInfo);

        assertThat(store.get("pwd:reset:new-user")).isEmpty();
        verify(mail, never()).sendPasswordResetCode(anyString(), anyString());
    }

    @Test
    void validCodeChangesBcryptHashAndRevokesSessions() {
        UserAccount user = new UserAccount("alice", "old-hash", "alice@example.com");
        when(users.findByUsername("alice")).thenReturn(Optional.of(user));
        when(encoder.encode("NewPass123")).thenReturn("new-hash");
        store.put("pwd:reset:alice", "123456", java.time.Duration.ofSeconds(600));

        service.reset("alice", "123456", "NewPass123", "NewPass123", requestInfo);

        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
        verify(users).saveAndFlush(user);
        verify(sessions).revokeAll("alice");
        verify(audit).record("alice", true, requestInfo);
        assertThat(store.get("pwd:reset:alice")).isEmpty();
    }

    @Test
    void fifthWrongCodeExhaustsAttempts() {
        store.put("pwd:reset:alice", "123456", java.time.Duration.ofSeconds(600));
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> service.reset("alice", "000000", "NewPass123", "NewPass123", requestInfo))
                    .isInstanceOf(AppException.class)
                    .extracting(error -> ((AppException) error).errorCode())
                    .isEqualTo(ErrorCode.PASSWORD_RESET_CODE_INVALID);
        }

        assertThatThrownBy(() -> service.reset("alice", "000000", "NewPass123", "NewPass123", requestInfo))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).errorCode())
                .isEqualTo(ErrorCode.PASSWORD_RESET_ATTEMPTS_EXCEEDED);
        verify(users, never()).saveAndFlush(org.mockito.ArgumentMatchers.any());
    }
}
