package com.example.loginsystem.api;

import com.fasterxml.jackson.annotation.JsonInclude;

public record ApiResponse<T>(String code, String message, T data,
                             @JsonInclude(JsonInclude.Include.NON_NULL) Object details) {
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>("OK", "ok", data, null);
    }

    public static ApiResponse<Void> ok(String message) {
        return new ApiResponse<>("OK", message, null, null);
    }

    public static ApiResponse<Void> failure(String code, String message, Object details) {
        return new ApiResponse<>(code, message, null, details);
    }
}
