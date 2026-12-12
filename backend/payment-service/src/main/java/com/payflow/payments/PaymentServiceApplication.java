package com.payflow.payments;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * payment-service: ciclo de vida dos pagamentos (máquina de estados) e orquestração do débito
 * via mensageria (saga coreografada com o account-service). Não guarda saldo.
 */
@SpringBootApplication(scanBasePackages = {"com.payflow.payments", "com.payflow.common"})
@EntityScan(basePackages = {"com.payflow.payments", "com.payflow.common.outbox"})
@EnableJpaRepositories(basePackages = {"com.payflow.payments", "com.payflow.common.outbox"})
@EnableScheduling
@ConfigurationPropertiesScan
public class PaymentServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(PaymentServiceApplication.class, args);
    }
}
