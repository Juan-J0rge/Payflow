package com.payflow.accounts;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * account-service: dono das contas, do saldo e do ledger (livro de lançamentos).
 * <p>
 * Toda movimentação de dinheiro (depósito, transferência, débito de pagamento) acontece aqui,
 * dentro de UMA transação do PostgreSQL. Por isso transferências não precisam de saga:
 * débito e crédito estão no mesmo banco.
 * <p>
 * Varre também {@code com.payflow.common}: tratamento de erros, segurança (resource server),
 * topologia do RabbitMQ e outbox.
 */
@SpringBootApplication(scanBasePackages = {"com.payflow.accounts", "com.payflow.common"})
@EntityScan(basePackages = {"com.payflow.accounts", "com.payflow.common.outbox"})
@EnableJpaRepositories(basePackages = {"com.payflow.accounts", "com.payflow.common.outbox"})
@EnableScheduling
@ConfigurationPropertiesScan
public class AccountServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AccountServiceApplication.class, args);
    }
}
