package com.example.loginsystem.api;

public final class UsernameRules {
    public static final String REGEX = "^[A-Za-z0-9_.-]{3,32}$";
    public static final String MESSAGE = "用户名须为3至32位字母、数字、点、下划线或连字符";

    private UsernameRules() {}
}
