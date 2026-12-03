package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Respuesta del prestador ante una visita previa solicitada o reprogramada por el cliente:
 * <ul>
 *   <li>{@code ACCEPT}: confirma la fecha/hora propuesta por el cliente.</li>
 *   <li>{@code COUNTER_PROPOSE}: propone una fecha/hora alternativa que el cliente debera aceptar.</li>
 * </ul>
 */
public record ProviderOnsiteVisitDecisionRequest(
        @NotBlank(message = "Indica la accion sobre la visita previa (ACCEPT o COUNTER_PROPOSE)")
        String decision,

        LocalDateTime proposedScheduledAt,

        @Size(max = 500, message = "La nota no puede exceder 500 caracteres")
        String note
) {}
