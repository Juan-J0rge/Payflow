package com.payflow.transactions;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * transaction-service: o "lado de leitura" (CQRS) do PayFlow.
 * <p>
 * Não movimenta dinheiro. Ele consome eventos do account-service e do payment-service e mantém
 * uma tabela {@code movements} otimizada para consultas: histórico com filtros e dashboard.
 * A fonte da verdade do saldo continua sendo o ledger do account-service.
 * <p>
 * Varre apenas os pacotes do common que usa (sem {@code common.outbox}: este serviço não publica eventos).
 */
@SpringBootApplication(scanBasePackages = {
        "com.payflow.transactions",
        "com.payflow.common.error",
        "com.payflow.common.security",
        "com.payflow.common.messaging",
        "com.payflow.common.web"
})
@ConfigurationPropertiesScan
public class TransactionServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(TransactionServiceApplication.class, args);
    }
}
