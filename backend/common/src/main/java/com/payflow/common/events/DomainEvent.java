package com.payflow.common.events;

import java.time.Instant;
import java.util.UUID;

/**
 * Contrato mínimo de todo evento publicado no RabbitMQ.
 * <ul>
 *   <li>{@code eventId}: identidade única — consumidores usam para descartar duplicatas (idempotência).</li>
 *   <li>{@code occurredAt}: momento em que o fato aconteceu (UTC).</li>
 * </ul>
 * Eventos descrevem fatos no passado ("TransactionCompleted"), nunca ordens — exceto
 * comandos assíncronos explícitos, como {@link PaymentDebitRequestedEvent}.
 */
public interface DomainEvent {

    UUID eventId();

    Instant occurredAt();
}
