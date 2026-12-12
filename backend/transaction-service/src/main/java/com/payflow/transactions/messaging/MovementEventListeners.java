package com.payflow.transactions.messaging;

import com.payflow.common.events.LedgerTransactionCompletedEvent;
import com.payflow.common.events.PaymentStatusChangedEvent;
import com.payflow.common.messaging.RabbitTopology;
import com.payflow.transactions.cache.DashboardCache;
import com.payflow.transactions.service.MovementProjector;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;

/**
 * Consumidores do read model. A invalidação do cache acontece DEPOIS do commit da projeção
 * (o método do projetor já retornou): invalidar antes poderia fazer um leitor recalcular
 * o resumo sem a linha nova e gravá-lo de novo no cache.
 */
@Component
public class MovementEventListeners {

    private final MovementProjector projector;
    private final DashboardCache cache;

    public MovementEventListeners(MovementProjector projector, DashboardCache cache) {
        this.projector = projector;
        this.cache = cache;
    }

    @RabbitListener(queues = RabbitTopology.Q_TRANSACTION_LEDGER_EVENTS)
    public void onLedgerTransaction(LedgerTransactionCompletedEvent event) {
        invalidate(projector.project(event));
    }

    @RabbitListener(queues = RabbitTopology.Q_TRANSACTION_PAYMENT_EVENTS)
    public void onPaymentStatusChanged(PaymentStatusChangedEvent event) {
        invalidate(projector.project(event));
    }

    private void invalidate(Set<UUID> users) {
        if (!users.isEmpty()) {
            cache.invalidate(users);
        }
    }
}
