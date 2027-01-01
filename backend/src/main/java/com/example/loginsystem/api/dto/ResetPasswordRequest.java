package com.example.loginsystem.api.dto;

import com.example.loginsystem.api.UsernameRules;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "用户名不能为空")
        @Pattern(regexp = UsernameRules.REGEX, message = UsernameRules.MESSAGE)
        String username,
        @NotBlank(message = "验证码不能为空")
        @Pattern(regexp = "^\\d{6}$", message = "验证码须为6位数字")
        String code,
        @NotBlank(message = "新密码不能为空")
        @Size(min = 8, max = 64, message = "新密码须为8至64个字符")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "新密码须同时包含字母和数字")
        String newPassword,
        @NotBlank(message = "确认密码不能为空")
        String confirmPassword
) {}
