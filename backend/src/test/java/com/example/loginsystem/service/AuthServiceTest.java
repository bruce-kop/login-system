package com.example.loginsystem.service;

import com.example.loginsystem.api.AppException;
import com.example.loginsystem.api.ErrorCode;
import com.example.loginsystem.domain.UserAccount;
import com.example.loginsystem.repository.UserAccountRepository;
import com.example.loginsystem.security.JwtService;
import com.example.loginsystem.security.TokenBlacklistService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {
    private CaptchaService captcha;
    private UserAccountRepository users;
    private PasswordEncoder encoder;
    private LoginAttemptService attempts;
    private TokenSessionService sessions;
    private JwtService jwt;
    private TokenBlacklistService blacklist;
    private AuditService audit;
    private AuthService service;
    private final RequestInfo requestInfo = new RequestInfo("127.0.0.1", "JUnit");

    @BeforeEach
    void setUp() {
        captcha = mock(CaptchaService.class);
        users = mock(UserAccountRepository.class);
        encoder = mock(PasswordEncoder.class);
        attempts = mock(LoginAttemptService.class);
        sessions = mock(TokenSessionService.class);
        jwt = mock(JwtService.class);
        blacklist = mock(TokenBlacklistService.class);
        audit = mock(AuditService.class);
        when(encoder.encode(anyString())).thenReturn("dummy-hash");
        when(attempts.lockRemainingSeconds(anyString())).thenReturn(Optional.empty());
        service = new AuthService(captcha, users, encoder, attempts, sessions, jwt, blacklist, audit);
    }

    @Test
    void successfulRememberMeLoginIssuesBothTokensAndAuditsSuccess() {
        UserAccount user = new UserAccount("alice", "stored-hash", "alice@example.com");
        when(users.findByUsername("alice")).thenReturn(Optional.of(user));
        when(encoder.matches("S3cret!Pass", "stored-hash")).thenReturn(true);
        when(sessions.issueAccess("alice"))
                .thenReturn(new JwtService.IssuedToken("jwt", "jti", Instant.now().plusSeconds(900), 900));
        when(sessions.issueRefresh("alice")).thenReturn("refresh");

        AuthService.LoginOutcome outcome = service.login("alice", "S3cret!Pass", "captcha-id", "Abcd",
                true, requestInfo);

        assertThat(outcome.response().accessToken()).isEqualTo("jwt");
        assertThat(outcome.refreshToken()).isEqualTo("refresh");
        verify(attempts).clear("alice");
        verify(audit).record("alice", true, requestInfo);
        InOrder order = inOrder(captcha, attempts, users);
        order.verify(captcha).verify("captcha-id", "Abcd");
        order.verify(attempts).lockRemainingSeconds("alice");
        order.verify(users).findByUsername("alice");
    }

    @Test
    void nonexistentAccountUsesUnifiedErrorWithoutWritingFailureCounter() {
        when(users.findByUsername("nobody")).thenReturn(Optional.empty());
        when(encoder.matches("S3cret!Pass", "dummy-hash")).thenReturn(true);

        assertThatThrownBy(() -> service.login("nobody", "S3cret!Pass", "captcha-id", "Abcd",
                false, requestInfo))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).errorCode())
                        .isEqualTo(ErrorCode.INVALID_CREDENTIALS));

        verify(attempts, never()).recordFailure("nobody");
        verify(audit).record("nobody", false, requestInfo);
    }

    @Test
    void lockedAccountStopsBeforePasswordVerification() {
        when(attempts.lockRemainingSeconds("alice")).thenReturn(Optional.of(600L));

        assertThatThrownBy(() -> service.login("alice", "S3cret!Pass", "captcha-id", "Abcd",
                false, requestInfo))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).errorCode())
                        .isEqualTo(ErrorCode.ACCOUNT_LOCKED));

        verify(captcha).verify("captcha-id", "Abcd");
        verify(users, never()).findByUsername(anyString());
        verify(encoder, never()).matches(anyString(), anyString());
    }
}
