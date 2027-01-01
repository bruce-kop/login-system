package com.example.loginsystem.service;

import jakarta.servlet.http.HttpServletRequest;

public record RequestInfo(String ip, String userAgent) {
    public static RequestInfo from(HttpServletRequest request) {
        String realIp = request.getHeader("X-Real-IP");
        String ip = realIp == null || realIp.isBlank() ? request.getRemoteAddr() : realIp.trim();
        return new RequestInfo(truncate(ip, 45), truncate(request.getHeader("User-Agent"), 255));
    }

    private static String truncate(String value, int maxLength) {
        return value == null || value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
