package com.payflow.notifications;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * notification-service: transforma eventos financeiros em notificações internas para o usuário.
 * <p>
 * Totalmente desacoplado: se estiver fora do ar, as mensagens esperam na fila do RabbitMQ e são
 * processadas quando ele voltar — nenhuma transferência ou pagamento deixa de acontecer por isso.
 */
@SpringBootApplication(scanBasePackages = {
        "com.payflow.notifications",
        "com.payflow.common.error",
        "com.payflow.common.security",
        "com.payflow.common.messaging",
        "com.payflow.common.web"
})
public class NotificationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
    }
}
