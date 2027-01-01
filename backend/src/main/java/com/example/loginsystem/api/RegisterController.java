package com.example.loginsystem.api;

import com.example.loginsystem.api.dto.RegisterRequest;
import com.example.loginsystem.service.RegisterService;
import com.example.loginsystem.service.RequestInfo;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class RegisterController {
    private final RegisterService registerService;

    public RegisterController(RegisterService registerService) {
        this.registerService = registerService;
    }

    @PostMapping("/register")
    ApiResponse<Void> register(@RequestBody RegisterRequest body, HttpServletRequest request) {
        // 字段通过 Bean Validation 校验；服务在限流和图形验证码通过后执行，以满足固定安全顺序。
        registerService.register(body, RequestInfo.from(request));
        return ApiResponse.ok("注册成功，请登录");
    }
}
