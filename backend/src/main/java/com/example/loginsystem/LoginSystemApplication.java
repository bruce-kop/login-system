package com.example.loginsystem;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class LoginSystemApplication {
    public static void main(String[] args) {
        SpringApplication.run(LoginSystemApplication.class, args);
    }
}
