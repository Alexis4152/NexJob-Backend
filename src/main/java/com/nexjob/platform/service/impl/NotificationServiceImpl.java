package com.nexjob.platform.service.impl;

import com.nexjob.platform.dto.PageResponse;
import com.nexjob.platform.dto.response.NotificationResponse;
import com.nexjob.platform.entity.Booking;
import com.nexjob.platform.entity.Notification;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.exception.ResourceNotFoundException;
import com.nexjob.platform.mapper.NotificationMapper;
import com.nexjob.platform.repository.NotificationRepository;
import com.nexjob.platform.security.SecurityUtils;
import com.nexjob.platform.service.NotificationService;
import com.nexjob.platform.util.AfterCommitRunner;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L; // 30 minutos

    private final NotificationRepository notificationRepository;
    private final NotificationMapper notificationMapper;

    private final ConcurrentMap<Long, CopyOnWriteArrayList<SseEmitter>> emittersByUserId = new ConcurrentHashMap<>();

    @Override
    @Transactional
    public void notify(User recipient, Booking booking, String type, String title, String body, String link) {
        if (recipient == null) {
            return;
        }
        Notification saved = notificationRepository.save(Notification.builder()
                .user(recipient)
                .booking(booking)
                .type(type)
                .title(title)
                .body(body)
                .link(link)
                .isRead(false)
                .build());

        if (recipient.getId() != null) {
            Long recipientId = recipient.getId();
            NotificationResponse dto = notificationMapper.toResponse(saved);
            AfterCommitRunner.run(() -> pushRealtimeEvent(recipientId, "notification", dto));
        }
    }

    @Override
    public void pushRealtimeEvent(Long userId, String eventName, Object payload) {
        if (userId == null || payload == null) {
            return;
        }
        CopyOnWriteArrayList<SseEmitter> emitters = emittersByUserId.get(userId);
        if (emitters == null || emitters.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event()
                        .name(eventName)
                        .data(payload, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException ex) {
                removeEmitter(userId, emitter);
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public SseEmitter subscribe() {
        Long userId = currentUserId();
        long unread = notificationRepository.countByUser_IdAndIsReadFalse(userId);

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        emittersByUserId.computeIfAbsent(userId, k -> new CopyOnWriteArrayList<>()).add(emitter);

        emitter.onCompletion(() -> removeEmitter(userId, emitter));
        emitter.onTimeout(() -> {
            removeEmitter(userId, emitter);
            emitter.complete();
        });
        emitter.onError(ex -> removeEmitter(userId, emitter));

        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(Map.of("unreadCount", unread), MediaType.APPLICATION_JSON));
        } catch (IOException ex) {
            removeEmitter(userId, emitter);
        }

        return emitter;
    }

    private void removeEmitter(Long userId, SseEmitter emitter) {
        List<SseEmitter> list = emittersByUserId.get(userId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                emittersByUserId.remove(userId, list);
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> listMine(Pageable pageable) {
        return PageResponse.of(notificationRepository
                .findByUser_IdOrderByCreatedAtDesc(currentUserId(), pageable)
                .map(notificationMapper::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public long countMyUnread() {
        return notificationRepository.countByUser_IdAndIsReadFalse(currentUserId());
    }

    @Override
    @Transactional
    public void markRead(Long notificationId) {
        Notification notification = notificationRepository.findByIdAndUser_Id(notificationId, currentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Notificacion no encontrada: " + notificationId));
        notification.setIsRead(true);
        notificationRepository.save(notification);
    }

    @Override
    @Transactional
    public void markAllRead() {
        notificationRepository.markAllReadForUser(currentUserId());
    }

    private Long currentUserId() {
        User user = SecurityUtils.getCurrentUserOrNull();
        if (user == null) {
            throw new ResourceNotFoundException("No hay sesion activa");
        }
        return user.getId();
    }
}
