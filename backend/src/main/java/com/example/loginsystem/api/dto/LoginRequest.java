package com.example.loginsystem.api.dto;

import com.example.loginsystem.api.UsernameRules;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "用户名不能为空")
        @Pattern(regexp = UsernameRules.REGEX, message = UsernameRules.MESSAGE)
        String username,
        @NotBlank(message = "密码不能为空")
        @Size(max = 64, message = "密码不能超过64个字符")
        String password,
        @NotBlank(message = "验证码标识不能为空")
        @Size(max = 64, message = "验证码标识不正确")
        String captchaId,
        @NotBlank(message = "验证码不能为空")
        @Size(max = 8, message = "验证码不正确")
        String captchaCode,
        Boolean rememberMe
) {}
