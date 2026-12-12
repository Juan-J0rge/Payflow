package com.payflow.notifications.service;

import com.payflow.common.error.NotFoundException;
import com.payflow.common.web.PageResponse;
import com.payflow.common.web.Pagination;
import com.payflow.notifications.domain.Notification;
import com.payflow.notifications.repository.NotificationRepository;
import com.payflow.notifications.web.dto.NotificationResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {

    private final NotificationRepository repository;
    private final Clock clock;

    @Autowired
    public NotificationService(NotificationRepository repository) {
        this(repository, Clock.systemUTC());
    }

    NotificationService(NotificationRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Grava ignorando duplicatas. Retorna quantas notificações novas foram criadas. */
    @Transactional
    public int saveAll(List<Notification> notifications) {
        int created = 0;
        for (Notification n : notifications) {
            created += repository.insertIfAbsent(n);
        }
        return created;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(UUID userId, boolean unreadOnly, int page, int size) {
        var pageable = Pagination.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        Page<Notification> result = unreadOnly
                ? repository.findByUserIdAndReadFalse(userId, pageable)
                : repository.findByUserId(userId, pageable);
        return PageResponse.from(result, NotificationResponse::from);
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return repository.countByUserIdAndReadFalse(userId);
    }

    /** Idempotente: marcar uma notificação já lida não é erro. Notificação de outro usuário → 404. */
    @Transactional
    public void markRead(UUID userId, UUID notificationId) {
        if (repository.markRead(notificationId, userId, Instant.now(clock)) == 0
                && !repository.existsByIdAndUserId(notificationId, userId)) {
            throw new NotFoundException("NOTIFICATION_NOT_FOUND", "Notificação não encontrada.");
        }
    }

    @Transactional
    public int markAllRead(UUID userId) {
        return repository.markAllRead(userId, Instant.now(clock));
    }
}
