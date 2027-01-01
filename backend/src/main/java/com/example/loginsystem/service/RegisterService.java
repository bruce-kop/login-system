package com.example.loginsystem.service;

import com.example.loginsystem.api.AppException;
import com.example.loginsystem.api.ErrorCode;
import com.example.loginsystem.api.dto.RegisterRequest;
import com.example.loginsystem.config.AppProperties;
import com.example.loginsystem.domain.UserAccount;
import com.example.loginsystem.repository.UserAccountRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class RegisterService {
    private static final int AUDIT_USERNAME_LENGTH = 64;

    private final RateLimitService rateLimitService;
    private final CaptchaService captchaService;
    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final Validator validator;
    private final AppProperties properties;

    public RegisterService(RateLimitService rateLimitService, CaptchaService captchaService,
                           UserAccountRepository userRepository, PasswordEncoder passwordEncoder,
                           AuditService auditService, Validator validator, AppProperties properties) {
        this.rateLimitService = rateLimitService;
        this.captchaService = captchaService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.validator = validator;
        this.properties = properties;
    }

    @Transactional
    public void register(RegisterRequest submitted, RequestInfo requestInfo) {
        RegisterRequest request = submitted == null
                ? new RegisterRequest(null, null, null, null, null) : submitted;
        String auditUsername = auditUsername(request.username());
        AppProperties.Register register = properties.register();

        if (!rateLimitService.allow("register:rl:" + requestInfo.ip(), register.maxPerIp(),
                Duration.ofSeconds(register.windowSeconds()))) {
            auditService.recordRegistration(auditUsername, "RATE_LIMITED", requestInfo);
            throw new AppException(ErrorCode.TOO_MANY_REQUESTS);
        }

        try {
            captchaService.verify(request.captchaId(), request.captchaCode());
        } catch (AppException exception) {
            if (exception.errorCode() == ErrorCode.CAPTCHA_INVALID
                    || exception.errorCode() == ErrorCode.CAPTCHA_EXPIRED) {
                auditService.recordRegistration(auditUsername, exception.errorCode().name(), requestInfo);
            }
            throw exception;
        }

        Map<String, String> fieldErrors = validate(request);
        if (!fieldErrors.isEmpty()) {
            auditService.recordRegistration(auditUsername, "VALIDATION_FAILED", requestInfo);
            throw new AppException(ErrorCode.VALIDATION_ERROR, Map.of("fieldErrors", fieldErrors));
        }

        if (userRepository.findByUsername(request.username()).isPresent()) {
            auditService.recordRegistration(request.username(), "USERNAME_TAKEN", requestInfo);
            throw new AppException(ErrorCode.USERNAME_TAKEN);
        }

        UserAccount account = new UserAccount(request.username(),
                passwordEncoder.encode(request.password()), null);
        try {
            userRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException exception) {
            auditService.recordRegistration(request.username(), "USERNAME_TAKEN", requestInfo);
            throw new AppException(ErrorCode.USERNAME_TAKEN);
        }
        auditService.recordRegistration(request.username(), "SUCCESS", requestInfo);
    }

    private Map<String, String> validate(RegisterRequest request) {
        Set<ConstraintViolation<RegisterRequest>> violations = validator.validate(request);
        Map<String, ConstraintViolation<RegisterRequest>> selected = new LinkedHashMap<>();
        for (ConstraintViolation<RegisterRequest> violation : violations) {
            String field = violation.getPropertyPath().toString();
            ConstraintViolation<RegisterRequest> current = selected.get(field);
            if (current == null || priority(violation) < priority(current)) {
                selected.put(field, violation);
            }
        }

        Map<String, String> errors = new LinkedHashMap<>();
        List.of("username", "password", "confirmPassword", "captchaId", "captchaCode")
                .forEach(field -> {
                    ConstraintViolation<RegisterRequest> violation = selected.get(field);
                    if (violation != null) {
                        errors.put(field, violation.getMessage());
                    }
                });
        if (!errors.containsKey("confirmPassword")
                && request.password() != null && request.confirmPassword() != null
                && !request.password().equals(request.confirmPassword())) {
            errors.put("confirmPassword", "两次输入的密码不一致");
        }
        return errors;
    }

    private static int priority(ConstraintViolation<RegisterRequest> violation) {
        Object annotation = violation.getConstraintDescriptor().getAnnotation();
        if (annotation instanceof NotBlank) {
            return 0;
        }
        if (annotation instanceof Size) {
            return 1;
        }
        if (annotation instanceof Pattern) {
            return 2;
        }
        return 3;
    }

    private static String auditUsername(String username) {
        return username == null || username.length() <= AUDIT_USERNAME_LENGTH
                ? username : username.substring(0, AUDIT_USERNAME_LENGTH);
    }
}
