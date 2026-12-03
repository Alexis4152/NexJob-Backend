package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

/**
 * Elemento del portafolio publico verificado de un prestador: proviene exclusivamente
 * de contrataciones completadas y aprobadas en NexJob ({@code APROBADO}).
 */
@Builder
public record VerifiedPortfolioItemResponse(
        Long evidenceId,
        Long bookingId,
        String bookingFolio,
        Long serviceId,
        String serviceTitle,
        String url,
        String description,
        String stage,
        LocalDateTime completedAt
) {}
