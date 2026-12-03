package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

/**
 * Solicitud del prestador para responder publicamente a una resena recibida.
 */
@Builder
public record ReviewReplyRequest(
        @NotBlank(message = "La respuesta no puede estar vacia")
        @Size(max = 1000, message = "La respuesta no puede superar 1000 caracteres")
        String reply
) {}
