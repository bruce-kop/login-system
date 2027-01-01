package com.example.loginsystem.api;

import com.example.loginsystem.api.dto.TokenResponse;
import com.example.loginsystem.api.dto.UserView;
import com.example.loginsystem.config.AppProperties;
import com.example.loginsystem.security.JwtAuthenticationFilter;
import com.example.loginsystem.security.JwtService;
import com.example.loginsystem.security.SecurityConfig;
import com.example.loginsystem.security.TokenBlacklistService;
import com.example.loginsystem.service.AuthService;
import com.example.loginsystem.service.CaptchaService;
import com.example.loginsystem.service.PasswordResetService;
import com.example.loginsystem.service.RequestInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuthController.class, PasswordController.class, HealthController.class},
        excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
@EnableConfigurationProperties(AppProperties.class)
class ApiContractTest {
    @Autowired MockMvc mvc;
    @MockBean AuthService authService;
    @MockBean CaptchaService captchaService;
    @MockBean PasswordResetService passwordResetService;
    @MockBean JwtService jwtService;
    @MockBean TokenBlacklistService blacklistService;

    @Test
    void healthAndCaptchaArePublicAndUseTheirFixedShapes() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"status\":\"UP\"}"));

        when(captchaService.create()).thenReturn(new CaptchaService.CaptchaResult(
                "captcha-id", "data:image/png;base64,AA==", 300));
        mvc.perform(get("/api/auth/captcha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.message").value("ok"))
                .andExpect(jsonPath("$.data.captchaId").value("captcha-id"))
                .andExpect(jsonPath("$.data.expiresIn").value(300));
    }

    @Test
    void loginValidationReturnsFieldErrorsWithoutCallingService() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.details.fieldErrors.username").exists())
                .andExpect(jsonPath("$.details.fieldErrors.password").exists());
    }

    @Test
    void rememberMeLoginSetsSecureHttpOnlyStrictCookie() throws Exception {
        TokenResponse token = new TokenResponse("access-value", "Bearer", 900,
                new UserView("alice", "alice@example.com"));
        when(authService.login(eq("alice"), eq("S3cret!Pass"), eq("captcha-id"), eq("Abcd"),
                eq(true), any(RequestInfo.class))).thenReturn(new AuthService.LoginOutcome(token, "refresh-value"));

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice","password":"S3cret!Pass","captchaId":"captcha-id",
                                 "captchaCode":"Abcd","rememberMe":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").value("access-value"))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.user.username").value("alice"))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("refresh_token=refresh-value"),
                        org.hamcrest.Matchers.containsString("HttpOnly"),
                        org.hamcrest.Matchers.containsString("Secure"),
                        org.hamcrest.Matchers.containsString("SameSite=Strict"),
                        org.hamcrest.Matchers.containsString("Path=/api/auth"))));
    }

    @Test
    void lockedAccountErrorIncludesRemainingSeconds() throws Exception {
        when(authService.login(anyString(), anyString(), anyString(), anyString(), anyBoolean(), any()))
                .thenThrow(new AppException(ErrorCode.ACCOUNT_LOCKED, java.util.Map.of("lockRemainingSeconds", 600)));

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice","password":"S3cret!Pass","captchaId":"id","captchaCode":"Abcd"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"))
                .andExpect(jsonPath("$.details.lockRemainingSeconds").value(600));
    }

    @Test
    void protectedEndpointNeedsValidNonRevokedBearerToken() throws Exception {
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()));

        when(jwtService.parse("valid-token")).thenReturn(Optional.of(
                new JwtService.ParsedToken("alice", "jti", Instant.now().plusSeconds(900))));
        when(blacklistService.isRevoked("jti")).thenReturn(false);
        when(authService.currentUser("alice")).thenReturn(new UserView("alice", "alice@example.com"));

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer valid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("alice"));

        when(blacklistService.isRevoked("jti")).thenReturn(true);
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer valid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void logoutIsIdempotentAndClearsCookie() throws Exception {
        doNothing().when(authService).logout(any(), any());

        mvc.perform(post("/api/auth/logout"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("refresh_token="),
                        org.hamcrest.Matchers.containsString("Max-Age=0"))));
    }

    @Test
    void passwordEndpointsUseGenericMessageAndValidationEnvelope() throws Exception {
        doNothing().when(passwordResetService).requestCode(eq("alice"), any(RequestInfo.class));
        mvc.perform(post("/api/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("如该账号存在，验证码已发送"))
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()));

        mvc.perform(post("/api/password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice","code":"123456","newPassword":"short",
                                 "confirmPassword":"short"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details.fieldErrors.newPassword").exists());
    }
}
