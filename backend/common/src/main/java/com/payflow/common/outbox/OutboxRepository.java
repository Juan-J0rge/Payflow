package com.payflow.common.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * Busca um lote de eventos pendentes travando as linhas.
     * {@code SKIP LOCKED}: se houver 2 réplicas do serviço, cada uma pega linhas diferentes
     * em vez de publicar o mesmo evento em dobro ou ficar esperando.
     */
    @Query(value = """
            SELECT * FROM outbox_events
             WHERE published_at IS NULL
             ORDER BY created_at
             LIMIT :limit
             FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEvent> lockPendingBatch(@Param("limit") int limit);

    long countByPublishedAtIsNull();
}
