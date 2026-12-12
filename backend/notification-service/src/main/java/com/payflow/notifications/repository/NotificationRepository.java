package com.payflow.notifications.repository;

import com.payflow.notifications.domain.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /** Inserção idempotente: retorna 0 se a notificação (mesma dedup_key) já existia. */
    @Modifying
    @Query(value = """
            INSERT INTO notifications (id, dedup_key, user_id, type, title, message, reference_id, read, created_at)
            VALUES (:id, :dedupKey, :userId, :type, :title, :message, :referenceId, FALSE, :createdAt)
            ON CONFLICT (dedup_key) DO NOTHING
            """, nativeQuery = true)
    int insertIgnoringDuplicate(@Param("id") UUID id, @Param("dedupKey") String dedupKey,
                                @Param("userId") UUID userId, @Param("type") String type,
                                @Param("title") String title, @Param("message") String message,
                                @Param("referenceId") UUID referenceId, @Param("createdAt") Instant createdAt);

    default int insertIfAbsent(Notification n) {
        return insertIgnoringDuplicate(n.getId(), n.getDedupKey(), n.getUserId(), n.getType().name(), n.getTitle(),
                n.getMessage(), n.getReferenceId(), n.getCreatedAt());
    }

    Page<Notification> findByUserId(UUID userId, Pageable pageable);

    Page<Notification> findByUserIdAndReadFalse(UUID userId, Pageable pageable);

    long countByUserIdAndReadFalse(UUID userId);

    /** Filtra também por usuário: ninguém marca como lida a notificação de outra pessoa. */
    @Modifying
    @Query("update Notification n set n.read = true, n.readAt = :now where n.id = :id and n.userId = :userId and n.read = false")
    int markRead(@Param("id") UUID id, @Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Query("update Notification n set n.read = true, n.readAt = :now where n.userId = :userId and n.read = false")
    int markAllRead(@Param("userId") UUID userId, @Param("now") Instant now);

    boolean existsByIdAndUserId(UUID id, UUID userId);
}
