package com.example.loginsystem.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        Jwt jwt,
        long rememberMeTtl,
        long captchaTtl,
        Login login,
        Reset reset,
        Register register,
        Mail mail,
        Cookie cookie,
        Admin admin
) {
    public record Jwt(String secret, long accessTtl) {}
    public record Login(int maxFails, long lockSeconds) {}
    public record Reset(long codeTtl, int maxAttempts) {}
    public record Register(int maxPerIp, long windowSeconds) {}
    public record Mail(boolean devMode, String from) {}
    public record Cookie(boolean secure) {}
    public record Admin(String username, String email, String password) {}
}
