package com.payflow.payments.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.math.BigDecimal;
import java.time.Duration;

@ConfigurationProperties(prefix = "payflow.payments")
public record PaymentProperties(
        @DefaultValue("http://localhost:8082") String accountServiceUrl,
        @DefaultValue("10000.00") BigDecimal maxAmount,
        @DefaultValue("24h") Duration pendingExpiration
) {
}
