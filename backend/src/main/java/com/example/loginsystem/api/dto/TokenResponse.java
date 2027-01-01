package com.example.loginsystem.api.dto;

public record TokenResponse(String accessToken, String tokenType, long expiresIn, UserView user) {}
