package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public record SupportTicketResponse(
        Long id,
        Long bookingId,
        String bookingFolio,
        String contactEmail,
        String subject,
        String category,
        String message,
        String status,
        String adminResponse,
        LocalDateTime createdAt,
        LocalDateTime resolvedAt
) {}
