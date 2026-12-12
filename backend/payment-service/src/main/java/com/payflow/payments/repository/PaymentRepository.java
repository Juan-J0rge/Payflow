package com.payflow.payments.repository;

import com.payflow.payments.domain.Payment;
import com.payflow.payments.domain.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey);

    @EntityGraph(attributePaths = "history")
    Optional<Payment> findWithHistoryByIdAndUserId(UUID id, UUID userId);

    Page<Payment> findAllByUserId(UUID userId, Pageable pageable);

    Page<Payment> findAllByUserIdAndStatus(UUID userId, PaymentStatus status, Pageable pageable);

    /** Confirmar e cancelar ao mesmo tempo: o lock garante que só uma das ações vence. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id and p.userId = :userId")
    Optional<Payment> lockByIdAndUserId(@Param("id") UUID id, @Param("userId") UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> lockById(@Param("id") UUID id);

    /** Lote de pendentes vencidos; SKIP LOCKED evita disputa entre réplicas do serviço. */
    @Query(value = """
            SELECT * FROM payments
             WHERE status = 'PENDING' AND created_at < :cutoff
             ORDER BY created_at
             LIMIT :limit
             FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<Payment> lockExpiredPending(@Param("cutoff") Instant cutoff, @Param("limit") int limit);
}
