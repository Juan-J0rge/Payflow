package com.payflow.transactions.service;

import com.payflow.common.events.EntryDirection;
import com.payflow.common.events.LedgerTransactionCompletedEvent;
import com.payflow.common.events.PaymentStatusChangedEvent;
import com.payflow.common.events.TransactionType;
import com.payflow.transactions.domain.Movement;
import com.payflow.transactions.domain.MovementDirection;
import com.payflow.transactions.domain.MovementStatus;
import com.payflow.transactions.repository.MovementRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Projeta eventos em linhas de histórico (read model).
 * <p>
 * Chave de idempotência ({@code event_key}) derivada do FATO, não do envelope da mensagem:
 * <ul>
 *   <li>ledger: {@code transactionId:accountId:direção} — um lançamento por conta;</li>
 *   <li>pagamento: {@code paymentId:STATUS} — cada pagamento termina em um único estado final.</li>
 * </ul>
 * Assim, reentregas e até republicações do mesmo fato nunca duplicam o histórico.
 *
 * @return ids dos usuários afetados (para invalidar o cache do dashboard após o commit)
 */
@Service
public class MovementProjector {

    private static final Logger log = LoggerFactory.getLogger(MovementProjector.class);

    private final MovementRepository movements;

    public MovementProjector(MovementRepository movements) {
        this.movements = movements;
    }

    @Transactional
    public Set<UUID> project(LedgerTransactionCompletedEvent event) {
        Set<UUID> affectedUsers = new HashSet<>();
        UUID referenceId = event.type() == TransactionType.PAYMENT && event.paymentId() != null
                ? event.paymentId()
                : event.transactionId();
        for (LedgerTransactionCompletedEvent.Entry entry : event.entries()) {
            MovementDirection direction = entry.direction() == EntryDirection.CREDIT ? MovementDirection.IN : MovementDirection.OUT;
            Movement movement = new Movement(
                    event.transactionId() + ":" + entry.accountId() + ":" + direction,
                    entry.userId(),
                    entry.accountId(),
                    entry.accountNumber(),
                    referenceId,
                    event.type(),
                    direction,
                    MovementStatus.COMPLETED,
                    entry.amount(),
                    entry.counterpartyName(),
                    entry.counterpartyAccountNumber(),
                    event.description(),
                    event.occurredAt());
            if (movements.insertIfAbsent(movement) > 0) {
                affectedUsers.add(entry.userId());
            }
        }
        if (affectedUsers.isEmpty()) {
            log.debug("Evento {} já projetado; ignorado.", event.eventId());
        }
        return affectedUsers;
    }

    /**
     * Só FAILED e CANCELLED viram linha aqui: o pagamento COMPLETED já chegou pelo ledger
     * (com saldo e transação), então projetá-lo de novo duplicaria a saída.
     */
    @Transactional
    public Set<UUID> project(PaymentStatusChangedEvent event) {
        MovementStatus status = switch (event.toStatus()) {
            case "FAILED" -> MovementStatus.FAILED;
            case "CANCELLED" -> MovementStatus.CANCELLED;
            default -> null;
        };
        if (status == null) {
            return Set.of();
        }
        Movement movement = new Movement(
                event.paymentId() + ":" + status,
                event.userId(),
                event.accountId(),
                event.accountNumber(),
                event.paymentId(),
                TransactionType.PAYMENT,
                MovementDirection.OUT,
                status,
                event.amount(),
                event.beneficiaryName(),
                null,
                event.reason(),
                event.occurredAt());
        return movements.insertIfAbsent(movement) > 0 ? Set.of(event.userId()) : Set.of();
    }
}
