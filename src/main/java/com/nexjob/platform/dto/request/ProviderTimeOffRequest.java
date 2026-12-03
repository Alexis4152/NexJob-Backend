package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Solicitud del prestador para bloquear un rango de horas o dias libres en su calendario.
 */
public record ProviderTimeOffRequest(
        @NotNull(message = "La fecha y hora de inicio es obligatoria")
        LocalDateTime startAt,

        @NotNull(message = "La fecha y hora de fin es obligatoria")
        LocalDateTime endAt,

        @Size(max = 250, message = "El motivo no puede superar los 250 caracteres")
        String reason
) {}
