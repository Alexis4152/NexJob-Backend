package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public record ReviewResponse(
        Long id,
        Long bookingId,
        Long serviceId,
        String serviceTitle,
        String clientFirstName,
        String clientLastName,
        Integer rating,
        String comment,
        String providerReply,
        LocalDateTime providerRepliedAt,
        LocalDateTime createdAt
) {}
