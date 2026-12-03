package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Solicitud del prestador para adelantar o reprogramar la fecha/hora de una visita,
 * sujeta a la aprobacion explicita del cliente.
 */
public record BookingRescheduleRequest(
        @NotNull(message = "La nueva fecha y hora propuesta es obligatoria")
        LocalDateTime proposedScheduledAt,

        @NotBlank(message = "Indica el motivo del cambio de fecha u horario")
        @Size(max = 1000, message = "El motivo no puede exceder 1000 caracteres")
        String reason
) {}
