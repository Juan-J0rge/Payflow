package com.payflow.accounts.messaging;

import com.payflow.accounts.service.PaymentDebitService;
import com.payflow.common.events.PaymentDebitRequestedEvent;
import com.payflow.common.messaging.RabbitTopology;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Consumidor dos pedidos de débito de pagamento.
 * <p>
 * Acknowledgement automático do Spring: o ACK só é enviado ao RabbitMQ depois que este método
 * termina sem exceção — ou seja, depois do commit da transação do service. Se o serviço cair no meio,
 * a mensagem volta para a fila e é reprocessada (por isso o service é idempotente).
 */
@Component
public class PaymentDebitRequestListener {

    private final PaymentDebitService service;

    public PaymentDebitRequestListener(PaymentDebitService service) {
        this.service = service;
    }

    @RabbitListener(queues = RabbitTopology.Q_ACCOUNT_PAYMENT_DEBIT_REQUESTS)
    public void onDebitRequested(PaymentDebitRequestedEvent event) {
        service.process(event);
    }
}
