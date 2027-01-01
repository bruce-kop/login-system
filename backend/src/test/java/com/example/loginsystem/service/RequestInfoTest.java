package com.example.loginsystem.service;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class RequestInfoTest {
    @Test
    void usesTrustedRealIpInsteadOfSpoofableForwardedFor() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.8");
        request.addHeader("X-Forwarded-For", "203.0.113.99");
        request.addHeader("X-Real-IP", "198.51.100.7");

        assertThat(RequestInfo.from(request).ip()).isEqualTo("198.51.100.7");
    }

    @Test
    void ignoresForwardedForAndFallsBackToRemoteAddressWithoutRealIp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.8");
        request.addHeader("X-Forwarded-For", "203.0.113.99");

        assertThat(RequestInfo.from(request).ip()).isEqualTo("10.0.0.8");
    }
}
