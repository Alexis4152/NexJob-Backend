package com.nexjob.platform.dto.response;

import java.time.LocalDateTime;

/**
 * Bloque horario candidato para un prestador en una fecha determinada, indicando si se encuentra
 * disponible o bloqueado por otra cita/dia libre.
 */
public record AvailableSlotResponse(
        LocalDateTime startAt,
        LocalDateTime endAt,
        String label,
        boolean available,
        String reason
) {}
