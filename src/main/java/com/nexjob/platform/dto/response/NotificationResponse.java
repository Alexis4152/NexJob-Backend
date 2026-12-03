package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public record NotificationResponse(
        Long id,
        String type,
        String title,
        String body,
        String link,
        Boolean isRead,
        LocalDateTime createdAt
) {}
