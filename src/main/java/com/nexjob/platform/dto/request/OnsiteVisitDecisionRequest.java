package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Respuesta del cliente ante una solicitud de visita previa de evaluacion en sitio:
 * <ul>
 *   <li>{@code ACCEPT}: acepta la visita y la fecha/hora propuesta por el prestador.</li>
 *   <li>{@code PROPOSE_RESCHEDULE}: propone una nueva fecha/hora tras ponerse de acuerdo con el
 *       prestador en el chat interno (requiere confirmacion del prestador).</li>
 *   <li>{@code REJECT}: declina la visita previa (libera el espacio en la agenda del prestador).</li>
 * </ul>
 */
public record OnsiteVisitDecisionRequest(
        @NotBlank(message = "Indica la accion sobre la visita previa (ACCEPT, PROPOSE_RESCHEDULE o REJECT)")
        String decision,

        LocalDateTime proposedScheduledAt,

        @Size(max = 255, message = "La direccion no puede exceder 255 caracteres")
        String addressLine,

        @Size(max = 100, message = "La ciudad no puede exceder 100 caracteres")
        String city,

        @Size(max = 500, message = "La nota no puede exceder 500 caracteres")
        String note
) {}
