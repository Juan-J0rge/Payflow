package com.payflow.payments.scheduling;

import com.payflow.payments.service.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Job periódico que cancela pagamentos pendentes vencidos. */
@Component
@ConditionalOnProperty(prefix = "payflow.payments.expiration", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PaymentExpirationJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentExpirationJob.class);

    private final PaymentService paymentService;

    public PaymentExpirationJob(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Scheduled(fixedDelayString = "${payflow.payments.expiration-check-interval-ms:300000}",
            initialDelayString = "${payflow.payments.expiration-check-interval-ms:300000}")
    public void run() {
        int expired = paymentService.expirePending();
        if (expired > 0) {
            log.info("{} pagamento(s) pendente(s) expirado(s)", expired);
        }
    }
}
