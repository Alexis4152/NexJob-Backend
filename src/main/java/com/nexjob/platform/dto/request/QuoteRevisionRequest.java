package com.nexjob.platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Solicitud del cliente para pedir un ajuste o recotizacion sobre el presupuesto enviado por el
 * prestador (ej. ajustar alcance o indicar que el cliente comprara el material), sin rechazar ni
 * cerrar definitivamente la contratacion.
 */
public record QuoteRevisionRequest(
        @NotBlank(message = "Explica que ajuste o cambio necesitas en la cotizacion")
        @Size(max = 500, message = "La nota de ajuste no puede exceder 500 caracteres")
        String revisionNote
) {
}
