package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Solicitud para enviar un mensaje dentro del chat interno de una contratacion.
 */
public record BookingMessageRequest(
        @NotBlank(message = "Escribe un mensaje antes de enviar")
        @Size(max = 1000, message = "El mensaje no puede exceder 1000 caracteres")
        String content
) {
}
