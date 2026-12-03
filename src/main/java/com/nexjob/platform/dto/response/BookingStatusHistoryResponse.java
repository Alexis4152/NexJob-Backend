package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public record BookingStatusHistoryResponse(
        String previousStatus,
        String newStatus,
        LocalDateTime changedAt,
        String note
) {}
