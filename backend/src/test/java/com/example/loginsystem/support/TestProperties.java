package com.example.loginsystem.support;

import com.example.loginsystem.config.AppProperties;

public final class TestProperties {
    private TestProperties() {}

    public static AppProperties create() {
        return new AppProperties(
                new AppProperties.Jwt("0123456789abcdef0123456789abcdef", 900),
                604800,
                300,
                new AppProperties.Login(5, 900),
                new AppProperties.Reset(600, 5),
                new AppProperties.Register(10, 600),
                new AppProperties.Mail(true, "no-reply@example.com"),
                new AppProperties.Cookie(true),
                new AppProperties.Admin("", "", "")
        );
    }
}
