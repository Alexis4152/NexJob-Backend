package com.nexjob.platform.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

/**
 * Ventana de tiempo ocupada en el calendario publico de un prestador (ya sea por una contratacion
 * activa con duracion estimada o por un bloqueo de dias libres).
 */
@Builder
public record BusyWindowResponse(
        LocalDateTime startAt,
        LocalDateTime endAt,
        String type,
        String label
) {}
