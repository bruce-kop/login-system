package com.example.loginsystem.service;

import com.example.loginsystem.api.AppException;
import com.example.loginsystem.api.ErrorCode;
import com.example.loginsystem.api.dto.TokenResponse;
import com.example.loginsystem.api.dto.UserView;
import com.example.loginsystem.domain.UserAccount;
import com.example.loginsystem.repository.UserAccountRepository;
import com.example.loginsystem.security.JwtService;
import com.example.loginsystem.security.TokenBlacklistService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

@Service
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private final CaptchaService captchaService;
    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptService loginAttemptService;
    private final TokenSessionService tokenSessionService;
    private final JwtService jwtService;
    private final TokenBlacklistService blacklistService;
    private final AuditService auditService;
    private final String dummyHash;

    public AuthService(CaptchaService captchaService, UserAccountRepository userRepository,
                       PasswordEncoder passwordEncoder, LoginAttemptService loginAttemptService,
                       TokenSessionService tokenSessionService, JwtService jwtService,
                       TokenBlacklistService blacklistService, AuditService auditService) {
        this.captchaService = captchaService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.loginAttemptService = loginAttemptService;
        this.tokenSessionService = tokenSessionService;
        this.jwtService = jwtService;
        this.blacklistService = blacklistService;
        this.auditService = auditService;
        this.dummyHash = passwordEncoder.encode("timing-equalization-only");
    }

    public LoginOutcome login(String username, String password, String captchaId, String captchaCode,
                              boolean rememberMe, RequestInfo requestInfo) {
        captchaService.verify(captchaId, captchaCode);
        loginAttemptService.lockRemainingSeconds(username).ifPresent(remaining -> {
            throw new AppException(ErrorCode.ACCOUNT_LOCKED, Map.of("lockRemainingSeconds", remaining));
        });

        UserAccount user = userRepository.findByUsername(username).orElse(null);
        String hash = user == null ? dummyHash : user.getPasswordHash();
        boolean passwordMatches = passwordEncoder.matches(password, hash);
        if (user == null || !user.isEnabled() || !passwordMatches) {
            if (user != null) {
                loginAttemptService.recordFailure(username);
            }
            auditService.record(username, false, requestInfo);
            throw new AppException(ErrorCode.INVALID_CREDENTIALS);
        }

        loginAttemptService.clear(username);
        JwtService.IssuedToken access = tokenSessionService.issueAccess(username);
        String refresh = rememberMe ? tokenSessionService.issueRefresh(username) : null;
        auditService.record(username, true, requestInfo);
        TokenResponse response = new TokenResponse(access.value(), "Bearer", access.expiresIn(), view(user));
        return new LoginOutcome(response, refresh);
    }

    public UserView currentUser(String username) {
        return userRepository.findByUsername(username)
                .filter(UserAccount::isEnabled)
                .map(AuthService::view)
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
    }

    public RotatedOutcome refresh(String refreshToken) {
        TokenSessionService.RotatedSession session = tokenSessionService.rotate(refreshToken);
        TokenResponse response = new TokenResponse(session.access().value(), "Bearer",
                session.access().expiresIn(), view(session.user()));
        return new RotatedOutcome(response, session.refreshToken());
    }

    public void logout(String authorizationHeader, String refreshToken) {
        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            try {
                jwtService.parse(authorizationHeader.substring(7).trim())
                        .ifPresent(token -> blacklistService.revoke(token.jti(), token.expiresAt()));
            } catch (RuntimeException exception) {
                log.warn("Unable to revoke access token during logout");
            }
        }
        try {
            tokenSessionService.revoke(refreshToken);
        } catch (RuntimeException exception) {
            log.warn("Unable to revoke refresh token during logout");
        }
    }

    private static UserView view(UserAccount user) {
        return new UserView(user.getUsername(), user.getEmail());
    }

    public record LoginOutcome(TokenResponse response, String refreshToken) {}
    public record RotatedOutcome(TokenResponse response, String refreshToken) {}
}
