package com.example.loginsystem.service;

import com.example.loginsystem.api.AppException;
import com.example.loginsystem.api.ErrorCode;
import com.example.loginsystem.support.InMemorySecurityStateStore;
import com.example.loginsystem.support.TestProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CaptchaServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void createsPngAndConsumesStoredCodeIgnoringCase() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        CaptchaService service = new CaptchaService(new com.example.loginsystem.state.RedisSecurityStateStore(redis),
                TestProperties.create());

        CaptchaService.CaptchaResult result = service.create();
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(values).set(eq("captcha:" + result.captchaId()), code.capture(), eq(Duration.ofSeconds(300)));
        byte[] png = Base64.getDecoder().decode(result.image().substring("data:image/png;base64,".length()));
        assertThat(png).startsWith((byte) 0x89, (byte) 0x50, (byte) 0x4e, (byte) 0x47);
        assertThat(code.getValue()).matches("[a-z2-9]{4}");
        assertThat(result.expiresIn()).isEqualTo(300);

        when(redis.execute(any(), eq(java.util.List.of("captcha:" + result.captchaId()))))
                .thenReturn(code.getValue());
        service.verify(result.captchaId(), code.getValue().toUpperCase());
        verify(redis).execute(any(), eq(java.util.List.of("captcha:" + result.captchaId())));
    }

    @Test
    void wrongAndMissingCodesHaveDistinctErrors() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(), eq(java.util.List.of("captcha:id")))).thenReturn("abcd", (String) null);
        CaptchaService service = new CaptchaService(new com.example.loginsystem.state.RedisSecurityStateStore(redis),
                TestProperties.create());

        assertThatThrownBy(() -> service.verify("id", "xxxx"))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).errorCode())
                .isEqualTo(ErrorCode.CAPTCHA_INVALID);
        assertThatThrownBy(() -> service.verify("id", "abcd"))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).errorCode())
                .isEqualTo(ErrorCode.CAPTCHA_EXPIRED);
    }
}
