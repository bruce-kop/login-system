package com.example.loginsystem.api;

import com.example.loginsystem.security.JwtAuthenticationFilter;
import com.example.loginsystem.security.JwtService;
import com.example.loginsystem.security.SecurityConfig;
import com.example.loginsystem.security.TokenBlacklistService;
import com.example.loginsystem.service.RegisterService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = RegisterController.class,
        excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class RegisterApiContractTest {
    private static final String REQUEST = """
            {"username":"new-user","password":"S3cret123","confirmPassword":"S3cret123",
             "captchaId":"captcha-id","captchaCode":"Abcd"}
            """;

    @Autowired MockMvc mvc;
    @MockBean RegisterService registerService;
    @MockBean JwtService jwtService;
    @MockBean TokenBlacklistService blacklistService;

    @Test
    void registrationIsPublicAndReturnsEnvelopeWithoutLoginState() throws Exception {
        doNothing().when(registerService).register(any(), any());

        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.message").value("注册成功，请登录"))
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.details").doesNotExist())
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void usernameConflictReturns409() throws Exception {
        doThrow(new AppException(ErrorCode.USERNAME_TAKEN)).when(registerService).register(any(), any());

        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USERNAME_TAKEN"))
                .andExpect(jsonPath("$.message").value("用户名已被使用"));
    }

    @Test
    void validationDetailsAndRateLimitUseUnifiedErrorEnvelope() throws Exception {
        doThrow(new AppException(ErrorCode.VALIDATION_ERROR,
                Map.of("fieldErrors", Map.of("confirmPassword", "两次输入的密码不一致"))))
                .when(registerService).register(any(), any());

        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details.fieldErrors.confirmPassword")
                        .value("两次输入的密码不一致"));

        doThrow(new AppException(ErrorCode.TOO_MANY_REQUESTS))
                .when(registerService).register(any(), any());
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"));
    }
}
