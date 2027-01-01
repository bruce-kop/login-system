package com.example.loginsystem.api;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "参数校验失败"),
    CAPTCHA_INVALID(HttpStatus.BAD_REQUEST, "验证码错误"),
    CAPTCHA_EXPIRED(HttpStatus.BAD_REQUEST, "验证码已过期"),
    USERNAME_TAKEN(HttpStatus.CONFLICT, "用户名已被使用"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "用户名或密码错误"),
    ACCOUNT_LOCKED(HttpStatus.FORBIDDEN, "账号已锁定，请稍后再试"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "未认证或登录状态已失效"),
    PASSWORD_RESET_CODE_INVALID(HttpStatus.BAD_REQUEST, "验证码错误"),
    PASSWORD_RESET_CODE_EXPIRED(HttpStatus.BAD_REQUEST, "验证码已过期"),
    PASSWORD_RESET_ATTEMPTS_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "验证码校验次数超限，请重新获取"),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "请求过于频繁，请稍后再试"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "服务暂时不可用，请稍后再试");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public HttpStatus status() { return status; }
    public String message() { return message; }
}
