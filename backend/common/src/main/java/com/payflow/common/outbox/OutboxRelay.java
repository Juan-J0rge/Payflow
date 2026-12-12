package com.payflow.common.outbox;

import com.payflow.common.messaging.RabbitTopology;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

/**
 * Publica no RabbitMQ os eventos pendentes da outbox (polling a cada segundo).
 * <p>
 * Fluxo de cada lote, dentro de UMA transação de banco:
 * <ol>
 *   <li>trava até N eventos pendentes ({@code FOR UPDATE SKIP LOCKED});</li>
 *   <li>publica cada um e espera o <b>publisher confirm</b> do broker (o RabbitMQ confirma que
 *       recebeu e persistiu a mensagem);</li>
 *   <li>marca como publicado; commit.</li>
 * </ol>
 * Se o broker cair no meio, os eventos não marcados serão reenviados no próximo ciclo.
 * Pode haver duplicata (publicou, mas o commit falhou) — por isso todo consumidor é idempotente.
 * <p>
 * Requer {@code spring.rabbitmq.publisher-confirm-type=simple}.
 * Pode ser desligado com {@code payflow.outbox.relay.enabled=false} (usado em testes).
 */
@Component
@ConditionalOnProperty(prefix = "payflow.outbox.relay", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final long CONFIRM_TIMEOUT_MS = 5_000;

    private final OutboxRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private final TransactionTemplate transactionTemplate;
    private final int batchSize;

    public OutboxRelay(OutboxRepository repository,
                       RabbitTemplate rabbitTemplate,
                       TransactionTemplate transactionTemplate,
                       @Value("${payflow.outbox.relay.batch-size:50}") int batchSize) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
        this.transactionTemplate = transactionTemplate;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${payflow.outbox.relay.interval-ms:1000}")
    public void publishPending() {
        Integer published = transactionTemplate.execute(status -> {
            List<OutboxEvent> batch = repository.lockPendingBatch(batchSize);
            int ok = 0;
            for (OutboxEvent event : batch) {
                try {
                    send(event);
                    event.markPublished(Instant.now());
                    ok++;
                } catch (Exception e) {
                    event.markFailure(e.getMessage());
                    log.warn("Falha ao publicar evento {} ({}): {}", event.getId(), event.getEventType(), e.getMessage());
                    // Para o lote: preserva a ordem e evita martelar um broker indisponível.
                    break;
                }
            }
            return ok;
        });
        if (published != null && published > 0) {
            log.debug("Outbox: {} evento(s) publicado(s)", published);
        }
    }

    private void send(OutboxEvent event) {
        MessageProperties props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setContentEncoding(StandardCharsets.UTF_8.name());
        props.setMessageId(event.getId().toString());
        props.setType(event.getEventType());
        props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        Message message = new Message(event.getPayload().getBytes(StandardCharsets.UTF_8), props);

        rabbitTemplate.invoke(ops -> {
            ops.send(RabbitTopology.EVENTS_EXCHANGE, event.getRoutingKey(), message);
            ops.waitForConfirmsOrDie(CONFIRM_TIMEOUT_MS);
            return null;
        });
    }
}
