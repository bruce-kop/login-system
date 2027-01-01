package com.example.loginsystem.api;

import com.example.loginsystem.api.dto.ForgotPasswordRequest;
import com.example.loginsystem.api.dto.ResetPasswordRequest;
import com.example.loginsystem.service.PasswordResetService;
import com.example.loginsystem.service.RequestInfo;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/password")
public class PasswordController {
    private final PasswordResetService passwordResetService;

    public PasswordController(PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/forgot")
    ApiResponse<Void> forgot(@Valid @RequestBody ForgotPasswordRequest body, HttpServletRequest request) {
        passwordResetService.requestCode(body.username(), RequestInfo.from(request));
        return ApiResponse.ok("如该账号存在，验证码已发送");
    }

    @PostMapping("/reset")
    ApiResponse<Void> reset(@Valid @RequestBody ResetPasswordRequest body, HttpServletRequest request) {
        passwordResetService.reset(body.username(), body.code(), body.newPassword(),
                body.confirmPassword(), RequestInfo.from(request));
        return ApiResponse.ok("密码已重置");
    }
}
