package com.payflow.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Configurações do auth-service ({@code payflow.auth.*} no application.yml).
 * Um record imutável e tipado é preferível a vários {@code @Value} espalhados:
 * fica tudo documentado em um lugar e validado na inicialização.
 */
@ConfigurationProperties("payflow.auth")
public record AuthProperties(
        @DefaultValue("payflow-auth-service") String issuer,
        @DefaultValue("15m") Duration accessTokenTtl,
        @DefaultValue("7d") Duration refreshTokenTtl,
        @DefaultValue("./data/jwt-key.json") String keyFile,
        @DefaultValue("false") boolean cookieSecure,
        @DefaultValue("5") int maxLoginAttempts,
        @DefaultValue("15m") Duration loginBlockDuration,
        @DefaultValue Admin admin
) {

    /** Administrador criado na inicialização se ainda não existir (não há cadastro público de ADMIN). */
    public record Admin(
            @DefaultValue("admin@payflow.local") String email,
            @DefaultValue("Admin@12345") String password,
            @DefaultValue("Administrador PayFlow") String name
    ) {
    }
}
