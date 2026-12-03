package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public record BookingEvidenceResponse(
        Long id,
        String url,
        String description,
        String stage,
        LocalDateTime createdAt
) {}
