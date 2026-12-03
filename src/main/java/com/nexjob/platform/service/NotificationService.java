package com.nexjob.platform.service;

import com.nexjob.platform.dto.PageResponse;
import com.nexjob.platform.dto.response.NotificationResponse;
import com.nexjob.platform.entity.Booking;
import com.nexjob.platform.entity.User;
import org.springframework.data.domain.Pageable;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Avisos internos (in-app) y stream en tiempo real (SSE) para clientes y prestadores. */
public interface NotificationService {

    /** Crea un aviso para {@code recipient} y lo transmite en tiempo real si tiene suscripcion SSE activa. */
    void notify(User recipient, Booking booking, String type, String title, String body, String link);

    /** Transmite un evento en tiempo real (SSE) directamente a las conexiones activas de {@code userId}. */
    default void pushRealtimeEvent(Long userId, String eventName, Object payload) {
    }

    /** Abre un stream Server-Sent Events (SSE) para el usuario autenticado. */
    SseEmitter subscribe();

    PageResponse<NotificationResponse> listMine(Pageable pageable);

    long countMyUnread();

    void markRead(Long notificationId);

    void markAllRead();
}
