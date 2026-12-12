package com.payflow.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Injetar um {@link Clock} em vez de chamar {@code Instant.now()} direto permite que os testes
 * controlem o tempo (ex.: simular um refresh token expirado).
 */
@Configuration
public class ClockConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
