package com.payflow.notifications.web;

import com.payflow.common.web.PageResponse;
import com.payflow.notifications.service.NotificationService;
import com.payflow.notifications.web.dto.NotificationResponse;
import com.payflow.notifications.web.dto.NotificationResponse.UnreadCount;
import com.payflow.notifications.web.dto.NotificationResponse.Updated;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notificações")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Lista as notificações do usuário (mais recentes primeiro)")
    public PageResponse<NotificationResponse> list(@AuthenticationPrincipal Jwt jwt,
                                                   @RequestParam(defaultValue = "false") boolean unreadOnly,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return service.list(userId(jwt), unreadOnly, page, size);
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Quantidade de notificações não lidas (para o sino)")
    public UnreadCount unreadCount(@AuthenticationPrincipal Jwt jwt) {
        return new UnreadCount(service.unreadCount(userId(jwt)));
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Marca uma notificação como lida")
    public ResponseEntity<Void> markRead(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        service.markRead(userId(jwt), id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/read-all")
    @Operation(summary = "Marca todas as notificações como lidas")
    public Updated markAllRead(@AuthenticationPrincipal Jwt jwt) {
        return new Updated(service.markAllRead(userId(jwt)));
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
