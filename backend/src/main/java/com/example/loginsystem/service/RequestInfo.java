package com.example.loginsystem.service;

import jakarta.servlet.http.HttpServletRequest;

public record RequestInfo(String ip, String userAgent) {
    public static RequestInfo from(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        String ip = forwarded == null || forwarded.isBlank()
                ? request.getRemoteAddr()
                : forwarded.split(",", 2)[0].trim();
        return new RequestInfo(truncate(ip, 45), truncate(request.getHeader("User-Agent"), 255));
    }

    private static String truncate(String value, int maxLength) {
        return value == null || value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
