package com.payflow.auth.web;

import com.payflow.auth.config.AuthProperties;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Cookie do refresh token:
 * <ul>
 *   <li>{@code HttpOnly}: JavaScript não consegue ler → um XSS não rouba o token de longa duração;</li>
 *   <li>{@code SameSite=Strict}: o navegador não envia o cookie em requisições originadas de outros sites (mitiga CSRF);</li>
 *   <li>{@code Path=/api/auth}: o cookie só trafega para os endpoints de autenticação;</li>
 *   <li>{@code Secure}: só via HTTPS (ligar em produção).</li>
 * </ul>
 * O access token fica apenas em memória no frontend e vai no header Authorization.
 */
@Component
public class RefreshCookieFactory {

    public static final String COOKIE_NAME = "payflow_refresh";
    private static final String PATH = "/api/auth";

    private final AuthProperties properties;
    private final Clock clock;

    public RefreshCookieFactory(AuthProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public ResponseCookie create(String value, Instant expiresAt) {
        return base(value).maxAge(Duration.between(clock.instant(), expiresAt)).build();
    }

    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .sameSite("Strict")
                .path(PATH);
    }
}
