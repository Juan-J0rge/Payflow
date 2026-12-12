package com.payflow.transactions.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Configuração do cache do dashboard ({@code payflow.dashboard.cache.*}). */
@ConfigurationProperties(prefix = "payflow.dashboard.cache")
public record DashboardCacheProperties(Duration ttl) {

    public DashboardCacheProperties {
        if (ttl == null || ttl.isNegative() || ttl.isZero()) {
            ttl = Duration.ofMinutes(5);
        }
    }
}
