package com.payflow.notifications.messaging;

import com.payflow.common.events.LedgerTransactionCompletedEvent;
import com.payflow.common.events.PaymentStatusChangedEvent;
import com.payflow.common.messaging.RabbitTopology;
import com.payflow.notifications.service.NotificationFactory;
import com.payflow.notifications.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Se o processamento lançar exceção, o Spring tenta de novo (até 4 vezes, com backoff) e, se
 * continuar falhando, rejeita a mensagem — o RabbitMQ a move para a DLQ ({@code <fila>.dlq})
 * para análise, sem travar as próximas mensagens.
 */
@Component
public class NotificationEventListeners {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventListeners.class);

    private final NotificationFactory factory;
    private final NotificationService service;

    public NotificationEventListeners(NotificationFactory factory, NotificationService service) {
        this.factory = factory;
        this.service = service;
    }

    @RabbitListener(queues = RabbitTopology.Q_NOTIFICATION_LEDGER_EVENTS)
    public void onLedgerTransaction(LedgerTransactionCompletedEvent event) {
        int created = service.saveAll(factory.from(event));
        log.debug("Evento {} → {} notificação(ões) nova(s)", event.eventId(), created);
    }

    @RabbitListener(queues = RabbitTopology.Q_NOTIFICATION_PAYMENT_EVENTS)
    public void onPaymentStatusChanged(PaymentStatusChangedEvent event) {
        int created = service.saveAll(factory.from(event));
        log.debug("Evento {} → {} notificação(ões) nova(s)", event.eventId(), created);
    }
}
