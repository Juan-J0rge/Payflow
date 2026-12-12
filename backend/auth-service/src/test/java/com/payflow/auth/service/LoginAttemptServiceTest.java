package com.payflow.auth.service;

import com.payflow.auth.AuthTestFixtures;
import com.payflow.common.error.TooManyRequestsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginAttemptServiceTest {

    @Mock
    StringRedisTemplate redis;
    @Mock
    ValueOperations<String, String> values;

    LoginAttemptService service;

    @BeforeEach
    void setUp() {
        service = new LoginAttemptService(redis, AuthTestFixtures.properties(Path.of("unused")));
        when(redis.opsForValue()).thenReturn(values);
    }

    @Test
    void bloqueiaAposCincoFalhas() {
        when(values.get("login:fail:ana@payflow.test")).thenReturn("5");
        assertThatThrownBy(() -> service.ensureNotBlocked("ana@payflow.test"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void permiteComMenosDeCincoFalhas() {
        when(values.get(anyString())).thenReturn("4");
        assertThatCode(() -> service.ensureNotBlocked("ana@payflow.test")).doesNotThrowAnyException();
    }

    @Test
    void primeiraFalhaDefineOTtlDaJanela() {
        when(values.increment("login:fail:ana@payflow.test")).thenReturn(1L);
        service.recordFailure("ana@payflow.test");
        verify(redis).expire("login:fail:ana@payflow.test", Duration.ofMinutes(15));
    }

    @Test
    void falhasSeguintesNaoRenovamOTtl() {
        when(values.increment(anyString())).thenReturn(3L);
        service.recordFailure("ana@payflow.test");
        verify(redis, never()).expire(anyString(), org.mockito.ArgumentMatchers.any(Duration.class));
    }

    @Test
    void redisForaDoArNaoImpedeLogin() {
        when(values.get(anyString())).thenThrow(new RedisConnectionFailureException("down"));
        assertThatCode(() -> service.ensureNotBlocked("ana@payflow.test")).doesNotThrowAnyException();
    }
}
