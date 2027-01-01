package com.example.loginsystem.security;

import com.example.loginsystem.config.AppProperties;
import com.example.loginsystem.support.TestProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {
    @Test
    void issuedTokenContainsRequiredClaimsAndVerifies() {
        JwtService service = new JwtService(TestProperties.create());

        JwtService.IssuedToken issued = service.issue("alice");
        JwtService.ParsedToken parsed = service.parse(issued.value()).orElseThrow();

        assertThat(parsed.username()).isEqualTo("alice");
        assertThat(parsed.jti()).isEqualTo(issued.jti()).isNotBlank();
        assertThat(issued.expiresIn()).isEqualTo(900);
        assertThat(parsed.expiresAt()).isAfter(issued.expiresAt().minusSeconds(1));
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtService service = new JwtService(TestProperties.create());
        String token = service.issue("alice").value();
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThat(service.parse(tampered)).isEmpty();
    }

    @Test
    void shortSecretFailsClosed() {
        AppProperties properties = new AppProperties(
                new AppProperties.Jwt("too-short", 900), 604800, 300,
                new AppProperties.Login(5, 900), new AppProperties.Reset(600, 5),
                new AppProperties.Register(10, 600),
                new AppProperties.Mail(true, "x@example.com"), new AppProperties.Cookie(true),
                new AppProperties.Admin("", "", ""));

        assertThatThrownBy(() -> new JwtService(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }
}
