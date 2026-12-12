package com.payflow.accounts.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

/**
 * Regras configuráveis (application.yml → {@code payflow.accounts.*}).
 * Usar um record imutável deixa claro que esses valores não mudam em tempo de execução.
 */
@ConfigurationProperties(prefix = "payflow.accounts")
public record AccountProperties(
        String branch,
        int maxAccountsPerUser,
        BigDecimal maxDepositAmount,
        BigDecimal maxTransferAmount
) {
}
