package com.nexjob.platform.dto.response;

import java.time.LocalDateTime;

/**
 * Representacion de un mensaje dentro del chat interno de una contratacion, con soporte opcional
 * para fotografia adjunta ({@code attachmentUrl}).
 */
public record BookingMessageResponse(
        Long id,
        Long bookingId,
        Long senderUserId,
        String senderName,
        String senderRole,
        String content,
        String attachmentUrl,
        Boolean wasFiltered,
        LocalDateTime createdAt
) {
    public BookingMessageResponse(Long id, Long bookingId, Long senderUserId, String senderName,
                                  String senderRole, String content, Boolean wasFiltered, LocalDateTime createdAt) {
        this(id, bookingId, senderUserId, senderName, senderRole, content, null, wasFiltered, createdAt);
    }
}
