package com.example.loginsystem.service;

import com.example.loginsystem.api.AppException;
import com.example.loginsystem.api.ErrorCode;
import com.example.loginsystem.api.dto.RegisterRequest;
import com.example.loginsystem.domain.UserAccount;
import com.example.loginsystem.repository.UserAccountRepository;
import com.example.loginsystem.support.TestProperties;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RegisterServiceTest {
    private RateLimitService rateLimit;
    private CaptchaService captcha;
    private UserAccountRepository users;
    private PasswordEncoder encoder;
    private AuditService audit;
    private RegisterService service;
    private final RequestInfo requestInfo = new RequestInfo("192.0.2.10", "JUnit");

    @BeforeEach
    void setUp() {
        rateLimit = mock(RateLimitService.class);
        captcha = mock(CaptchaService.class);
        users = mock(UserAccountRepository.class);
        encoder = new BCryptPasswordEncoder(4);
        audit = mock(AuditService.class);
        when(rateLimit.allow(anyString(), anyInt(), any())).thenReturn(true);
        when(users.findByUsername(anyString())).thenReturn(Optional.empty());
        when(users.saveAndFlush(any(UserAccount.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        service = new RegisterService(rateLimit, captcha, users, encoder, audit, validator,
                TestProperties.create());
    }

    @Test
    void createsActiveUserWithBcryptHashAndNullEmailThenAuditsSuccess() {
        service.register(validRequest(), requestInfo);

        verify(rateLimit).allow("register:rl:192.0.2.10", 10, Duration.ofSeconds(600));
        verify(captcha).verify("captcha-id", "Abcd");
        ArgumentCaptor<UserAccount> saved = ArgumentCaptor.forClass(UserAccount.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("new-user");
        assertThat(saved.getValue().getEmail()).isNull();
        assertThat(saved.getValue().isEnabled()).isTrue();
        assertThat(saved.getValue().getPasswordHash()).isNotEqualTo("S3cret123");
        assertThat(encoder.matches("S3cret123", saved.getValue().getPasswordHash())).isTrue();
        verify(audit).recordRegistration("new-user", "SUCCESS", requestInfo);
    }

    @Test
    void rateLimitRunsBeforeCaptchaAndUsernameLookup() {
        when(rateLimit.allow(anyString(), anyInt(), any())).thenReturn(false);

        assertError(() -> service.register(validRequest(), requestInfo), ErrorCode.TOO_MANY_REQUESTS);

        verify(audit).recordRegistration("new-user", "RATE_LIMITED", requestInfo);
        verify(captcha, never()).verify(anyString(), anyString());
        verify(users, never()).findByUsername(anyString());
    }

    @Test
    void invalidCaptchaIsAuditedAndPrecedesFieldValidation() {
        RegisterRequest request = new RegisterRequest("x", "short", "different", "id", "xxxx");
        doThrow(new AppException(ErrorCode.CAPTCHA_INVALID)).when(captcha).verify("id", "xxxx");

        assertError(() -> service.register(request, requestInfo), ErrorCode.CAPTCHA_INVALID);

        verify(audit).recordRegistration("x", "CAPTCHA_INVALID", requestInfo);
        verify(users, never()).findByUsername(anyString());
    }

    @Test
    void validatesPasswordAndReportsConfirmationMismatch() {
        RegisterRequest request = new RegisterRequest("new-user", "abcdefgh",
                "different1", "captcha-id", "Abcd");

        AppException error = catchThrowableOfType(() -> service.register(request, requestInfo),
                AppException.class);

        assertThat(error.errorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
        Map<?, ?> details = (Map<?, ?>) error.details();
        Map<?, ?> fields = (Map<?, ?>) details.get("fieldErrors");
        assertThat(fields.get("password")).isEqualTo("密码须同时包含字母和数字");
        assertThat(fields.get("confirmPassword")).isEqualTo("两次输入的密码不一致");
        verify(users, never()).saveAndFlush(any());
        verify(audit).recordRegistration("new-user", "VALIDATION_FAILED", requestInfo);
    }

    @Test
    void existingUsernameReturnsConflict() {
        when(users.findByUsername("new-user")).thenReturn(Optional.of(
                new UserAccount("new-user", "hash", "new@example.com")));

        assertError(() -> service.register(validRequest(), requestInfo), ErrorCode.USERNAME_TAKEN);

        verify(users, never()).saveAndFlush(any());
        verify(audit).recordRegistration("new-user", "USERNAME_TAKEN", requestInfo);
    }

    @Test
    void concurrentUniqueConstraintConflictIsConvertedToUsernameTaken() {
        when(users.saveAndFlush(any(UserAccount.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate uk_username"));

        assertError(() -> service.register(validRequest(), requestInfo), ErrorCode.USERNAME_TAKEN);

        verify(audit).recordRegistration("new-user", "USERNAME_TAKEN", requestInfo);
    }

    private static RegisterRequest validRequest() {
        return new RegisterRequest("new-user", "S3cret123", "S3cret123", "captcha-id", "Abcd");
    }

    private static void assertError(Runnable action, ErrorCode expected) {
        AppException error = catchThrowableOfType(action::run, AppException.class);
        assertThat(error.errorCode()).isEqualTo(expected);
    }
}
