package com.example.loginsystem.api.dto;

import com.example.loginsystem.api.UsernameRules;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ForgotPasswordRequest(
        @NotBlank(message = "用户名不能为空")
        @Pattern(regexp = UsernameRules.REGEX, message = UsernameRules.MESSAGE)
        String username
) {}
