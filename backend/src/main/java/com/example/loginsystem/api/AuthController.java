package com.example.loginsystem.api;

import com.example.loginsystem.api.dto.LoginRequest;
import com.example.loginsystem.api.dto.TokenResponse;
import com.example.loginsystem.api.dto.UserView;
import com.example.loginsystem.config.AppProperties;
import com.example.loginsystem.service.AuthService;
import com.example.loginsystem.service.CaptchaService;
import com.example.loginsystem.service.RequestInfo;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final String REFRESH_COOKIE = "refresh_token";

    private final AuthService authService;
    private final CaptchaService captchaService;
    private final AppProperties properties;

    public AuthController(AuthService authService, CaptchaService captchaService, AppProperties properties) {
        this.authService = authService;
        this.captchaService = captchaService;
        this.properties = properties;
    }

    @GetMapping("/captcha")
    ApiResponse<CaptchaService.CaptchaResult> captcha() {
        return ApiResponse.ok(captchaService.create());
    }

    @PostMapping("/login")
    ResponseEntity<ApiResponse<TokenResponse>> login(@Valid @RequestBody LoginRequest body,
                                                     HttpServletRequest request) {
        AuthService.LoginOutcome outcome = authService.login(body.username(), body.password(),
                body.captchaId(), body.captchaCode(), Boolean.TRUE.equals(body.rememberMe()), RequestInfo.from(request));
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
        if (outcome.refreshToken() != null) {
            builder.header(HttpHeaders.SET_COOKIE, refreshCookie(outcome.refreshToken(), properties.rememberMeTtl()).toString());
        }
        return builder.body(ApiResponse.ok(outcome.response()));
    }

    @PostMapping("/refresh")
    ResponseEntity<ApiResponse<TokenResponse>> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        AuthService.RotatedOutcome outcome = authService.refresh(refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(outcome.refreshToken(), properties.rememberMeTtl()).toString())
                .body(ApiResponse.ok(outcome.response()));
    }

    @PostMapping("/logout")
    ResponseEntity<ApiResponse<Void>> logout(
            @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        authService.logout(authorization, refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", 0).toString())
                .body(ApiResponse.ok("ok"));
    }

    @GetMapping("/me")
    ApiResponse<UserView> currentUser(Authentication authentication) {
        return ApiResponse.ok(authService.currentUser(authentication.getName()));
    }

    private ResponseCookie refreshCookie(String value, long maxAgeSeconds) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(properties.cookie().secure())
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(Duration.ofSeconds(maxAgeSeconds))
                .build();
    }
}
