package com.payflow.auth.service;

import com.payflow.auth.config.AuthProperties;
import com.payflow.common.error.TooManyRequestsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Locale;

/**
 * Bloqueio temporário após falhas de login (RN-04), usando Redis.
 * <p>
 * Por que Redis aqui? O contador precisa expirar sozinho (TTL de 15 min), ser compartilhado entre
 * várias instâncias do auth-service e ser atualizado atomicamente (INCR). Fazer isso no PostgreSQL
 * exigiria limpeza periódica e geraria escrita a cada tentativa de login.
 * <p>
 * Decisão de disponibilidade ("fail open"): se o Redis cair, o login continua funcionando sem a
 * proteção, em vez de derrubar o login de todos os usuários. O incidente aparece nos logs.
 */
@Service
public class LoginAttemptService {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptService.class);

    private final StringRedisTemplate redis;
    private final AuthProperties properties;

    public LoginAttemptService(StringRedisTemplate redis, AuthProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    public void ensureNotBlocked(String email) {
        if (isBlocked(email)) {
            throw new TooManyRequestsException("LOGIN_TEMPORARILY_BLOCKED",
                    "Muitas tentativas de login. Tente novamente em "
                            + properties.loginBlockDuration().toMinutes() + " minutos.");
        }
    }

    boolean isBlocked(String email) {
        try {
            String value = redis.opsForValue().get(key(email));
            return value != null && Integer.parseInt(value) >= properties.maxLoginAttempts();
        } catch (RuntimeException e) {
            log.warn("Redis indisponível ao consultar tentativas de login: {}", e.getMessage());
            return false;
        }
    }

    public void recordFailure(String email) {
        try {
            String key = key(email);
            Long attempts = redis.opsForValue().increment(key);
            // O TTL começa na primeira falha: a janela de 15 min é contada a partir dela.
            if (attempts != null && attempts == 1L) {
                redis.expire(key, properties.loginBlockDuration());
            }
        } catch (RuntimeException e) {
            log.warn("Redis indisponível ao registrar falha de login: {}", e.getMessage());
        }
    }

    public void reset(String email) {
        try {
            redis.delete(key(email));
        } catch (RuntimeException e) {
            log.warn("Redis indisponível ao limpar tentativas de login: {}", e.getMessage());
        }
    }

    static String key(String email) {
        return "login:fail:" + email.toLowerCase(Locale.ROOT);
    }
}
