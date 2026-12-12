package com.payflow.transactions.repository;

import com.payflow.transactions.domain.Movement;
import com.payflow.transactions.domain.MovementDirection;
import com.payflow.transactions.domain.MovementStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface MovementRepository extends JpaRepository<Movement, UUID>, JpaSpecificationExecutor<Movement> {

    /**
     * Inserção idempotente: se o evento já foi projetado (mesma event_key), o PostgreSQL ignora
     * a linha em vez de lançar erro. Retorna 1 se inseriu, 0 se era duplicata.
     * Mais simples e seguro que "SELECT para ver se existe e depois INSERT" (que tem corrida entre os dois passos).
     */
    @Modifying
    @Query(value = """
            INSERT INTO movements (id, event_key, user_id, account_id, account_number, reference_id, type,
                                   direction, status, amount, counterparty_name, counterparty_account_number,
                                   description, occurred_at, created_at)
            VALUES (:id, :eventKey, :userId, :accountId, :accountNumber, :referenceId, :type,
                    :direction, :status, :amount, :counterpartyName, :counterpartyAccountNumber,
                    :description, :occurredAt, :createdAt)
            ON CONFLICT (event_key) DO NOTHING
            """, nativeQuery = true)
    @SuppressWarnings("java:S107")
    int insertIgnoringDuplicate(@Param("id") UUID id,
                                @Param("eventKey") String eventKey,
                                @Param("userId") UUID userId,
                                @Param("accountId") UUID accountId,
                                @Param("accountNumber") String accountNumber,
                                @Param("referenceId") UUID referenceId,
                                @Param("type") String type,
                                @Param("direction") String direction,
                                @Param("status") String status,
                                @Param("amount") BigDecimal amount,
                                @Param("counterpartyName") String counterpartyName,
                                @Param("counterpartyAccountNumber") String counterpartyAccountNumber,
                                @Param("description") String description,
                                @Param("occurredAt") Instant occurredAt,
                                @Param("createdAt") Instant createdAt);

    default int insertIfAbsent(Movement m) {
        return insertIgnoringDuplicate(m.getId(), m.getEventKey(), m.getUserId(), m.getAccountId(),
                m.getAccountNumber(), m.getReferenceId(), m.getType().name(), m.getDirection().name(),
                m.getStatus().name(), m.getAmount(), m.getCounterpartyName(), m.getCounterpartyAccountNumber(),
                m.getDescription(), m.getOccurredAt(), m.getCreatedAt());
    }

    @Query("""
            select coalesce(sum(m.amount), cast(0 as BigDecimal)) from Movement m
             where m.userId = :userId and m.direction = :direction and m.status = :status
               and m.occurredAt >= :start and m.occurredAt < :end
            """)
    BigDecimal sumAmount(@Param("userId") UUID userId, @Param("direction") MovementDirection direction,
                         @Param("status") MovementStatus status, @Param("start") Instant start, @Param("end") Instant end);

    long countByUserIdAndStatusAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(
            UUID userId, MovementStatus status, Instant start, Instant end);

    List<Movement> findTop5ByUserIdOrderByOccurredAtDesc(UUID userId);

    /**
     * Totais por dia NO FUSO DO USUÁRIO ({@code AT TIME ZONE}), para o gráfico do dashboard.
     * Cada linha: [dia, total de entradas, total de saídas].
     */
    @Query(value = """
            SELECT CAST(occurred_at AT TIME ZONE :zone AS date) AS day,
                   COALESCE(SUM(CASE WHEN direction = 'IN'  THEN amount END), 0) AS total_in,
                   COALESCE(SUM(CASE WHEN direction = 'OUT' THEN amount END), 0) AS total_out
              FROM movements
             WHERE user_id = :userId
               AND status = 'COMPLETED'
               AND occurred_at >= :start AND occurred_at < :end
             GROUP BY day
             ORDER BY day
            """, nativeQuery = true)
    List<Object[]> dailyTotals(@Param("userId") UUID userId, @Param("zone") String zone,
                               @Param("start") Instant start, @Param("end") Instant end);
}
