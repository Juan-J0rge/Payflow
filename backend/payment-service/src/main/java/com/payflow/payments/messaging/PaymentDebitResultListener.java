package com.payflow.payments.messaging;

import com.payflow.common.events.PaymentDebitProcessedEvent;
import com.payflow.common.messaging.RabbitTopology;
import com.payflow.payments.service.PaymentService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Recebe do account-service o resultado do débito e conclui a saga do pagamento. */
@Component
public class PaymentDebitResultListener {

    private final PaymentService paymentService;

    public PaymentDebitResultListener(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @RabbitListener(queues = RabbitTopology.Q_PAYMENT_DEBIT_RESULTS)
    public void onDebitProcessed(PaymentDebitProcessedEvent event) {
        paymentService.handleDebitResult(event);
    }
}
