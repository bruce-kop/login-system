package com.example.loginsystem.api.dto;

import com.example.loginsystem.api.UsernameRules;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "用户名不能为空")
        @Pattern(regexp = UsernameRules.REGEX, message = UsernameRules.MESSAGE)
        String username,
        @NotBlank(message = "密码不能为空")
        @Size(min = 8, max = 64, message = "密码须为8至64个字符")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "密码须同时包含字母和数字")
        String password,
        @NotBlank(message = "确认密码不能为空")
        String confirmPassword,
        @NotBlank(message = "验证码标识不能为空")
        @Size(max = 64, message = "验证码标识不正确")
        String captchaId,
        @NotBlank(message = "验证码不能为空")
        @Size(max = 8, message = "验证码不正确")
        String captchaCode
) {}
