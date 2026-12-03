package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Respuesta del cliente (aprobar o rechazar) ante una solicitud de reprogramacion
 * de fecha/horario enviada por el prestador.
 */
public record RescheduleDecisionRequest(
        @NotNull(message = "Debes indicar si apruebas o rechazas el cambio de fecha/horario")
        Boolean approved,

        @Size(max = 500, message = "El comentario no puede exceder 500 caracteres")
        String note
) {}
