package com.payflow.common.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payflow.common.events.DomainEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Grava um evento na outbox. {@code Propagation.MANDATORY} faz o Spring lançar erro se
 * não houver transação aberta — impede o uso incorreto fora da transação de negócio,
 * que quebraria a garantia do padrão.
 */
@Component
public class OutboxWriter {

    private final OutboxRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxWriter(OutboxRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void write(String routingKey, UUID aggregateId, DomainEvent event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            repository.save(new OutboxEvent(
                    event.eventId(),
                    event.getClass().getSimpleName(),
                    routingKey,
                    aggregateId,
                    payload,
                    event.occurredAt()));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Falha ao serializar evento " + event.getClass().getSimpleName(), e);
        }
    }
}
