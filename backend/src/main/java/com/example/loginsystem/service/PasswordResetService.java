package com.example.loginsystem.service;

import com.example.loginsystem.api.AppException;
import com.example.loginsystem.api.ErrorCode;
import com.example.loginsystem.config.AppProperties;
import com.example.loginsystem.domain.UserAccount;
import com.example.loginsystem.repository.UserAccountRepository;
import com.example.loginsystem.state.SecurityStateStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class PasswordResetService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final UserAccountRepository userRepository;
    private final SecurityStateStore stateStore;
    private final RateLimitService rateLimitService;
    private final PasswordEncoder passwordEncoder;
    private final MailService mailService;
    private final TokenSessionService tokenSessionService;
    private final AuditService auditService;
    private final AppProperties properties;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(UserAccountRepository userRepository, SecurityStateStore stateStore,
                                RateLimitService rateLimitService, PasswordEncoder passwordEncoder,
                                MailService mailService, TokenSessionService tokenSessionService,
                                AuditService auditService, AppProperties properties) {
        this.userRepository = userRepository;
        this.stateStore = stateStore;
        this.rateLimitService = rateLimitService;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
        this.tokenSessionService = tokenSessionService;
        this.auditService = auditService;
        this.properties = properties;
    }

    public void requestCode(String username, RequestInfo requestInfo) {
        boolean usernameAllowed = rateLimitService.allow("rate:forgot:username:" + username, 1, Duration.ofMinutes(1));
        boolean ipAllowed = rateLimitService.allow("rate:forgot:ip:" + requestInfo.ip(), 10, Duration.ofHours(1));
        if (!usernameAllowed || !ipAllowed) {
            throw new AppException(ErrorCode.TOO_MANY_REQUESTS);
        }

        userRepository.findByUsername(username)
                .filter(user -> user.isEnabled() && user.getEmail() != null)
                .ifPresent(user -> {
            String code = String.format("%06d", random.nextInt(1_000_000));
            stateStore.put(codeKey(username), code, Duration.ofSeconds(properties.reset().codeTtl()));
            stateStore.delete(attemptsKey(username));
            try {
                mailService.sendPasswordResetCode(user.getEmail(), code);
            } catch (RuntimeException exception) {
                log.warn("Unable to send password reset email for username {}", username);
            }
        });
    }

    @Transactional
    public void reset(String username, String code, String newPassword, String confirmPassword,
                      RequestInfo requestInfo) {
        if (!newPassword.equals(confirmPassword)) {
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("confirmPassword", "两次输入的密码不一致");
            throw new AppException(ErrorCode.VALIDATION_ERROR, Map.of("fieldErrors", fields));
        }
        if (currentAttempts(username) >= properties.reset().maxAttempts()) {
            throw new AppException(ErrorCode.PASSWORD_RESET_ATTEMPTS_EXCEEDED);
        }
        String expected = stateStore.get(codeKey(username)).orElse(null);
        if (expected == null) {
            throw new AppException(ErrorCode.PASSWORD_RESET_CODE_EXPIRED);
        }
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), code.getBytes(StandardCharsets.UTF_8))) {
            long attempts = stateStore.incrementFixedWindow(attemptsKey(username),
                    Duration.ofSeconds(properties.reset().codeTtl()));
            if (attempts >= properties.reset().maxAttempts()) {
                throw new AppException(ErrorCode.PASSWORD_RESET_ATTEMPTS_EXCEEDED);
            }
            throw new AppException(ErrorCode.PASSWORD_RESET_CODE_INVALID);
        }

        UserAccount user = userRepository.findByUsername(username)
                .filter(UserAccount::isEnabled)
                .orElseThrow(() -> new AppException(ErrorCode.PASSWORD_RESET_CODE_EXPIRED));
        user.changePassword(passwordEncoder.encode(newPassword));
        userRepository.saveAndFlush(user);
        tokenSessionService.revokeAll(username);
        stateStore.delete(codeKey(username));
        stateStore.delete(attemptsKey(username));
        auditService.record(username, true, requestInfo);
    }

    private long currentAttempts(String username) {
        return stateStore.get(attemptsKey(username)).map(value -> {
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException exception) {
                return 0L;
            }
        }).orElse(0L);
    }

    private static String codeKey(String username) { return "pwd:reset:" + username; }
    private static String attemptsKey(String username) { return "pwd:reset:attempts:" + username; }
}
