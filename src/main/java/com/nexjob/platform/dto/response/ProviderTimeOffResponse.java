package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public record ProviderTimeOffResponse(
        Long id,
        LocalDateTime startAt,
        LocalDateTime endAt,
        String reason,
        LocalDateTime createdAt
) {}
